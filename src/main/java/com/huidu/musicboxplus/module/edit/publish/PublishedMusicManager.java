package com.huidu.musicboxplus.module.edit.publish;

import com.huidu.musicboxplus.MusicBox;
import com.huidu.musicboxplus.MusicBoxConfig;
import com.huidu.musicboxplus.common.lang.Lang;
import com.huidu.musicboxplus.common.utils.EconomyUtils;
import com.huidu.musicboxplus.common.utils.LogLocale;
import com.huidu.musicboxplus.common.utils.MessageUtils;
import com.huidu.musicboxplus.module.edit.PlayerMusic;
import com.huidu.musicboxplus.module.edit.publish.PurchaseJournal.Phase;
import com.huidu.musicboxplus.module.edit.publish.PurchaseJournal.Transaction;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.logging.Level;
import java.util.stream.Collectors;

public class PublishedMusicManager {

    private static volatile PublishedMusicManager instance;
    private static final Object LOCK = new Object();
    private File publishedFolder;
    private final File revenueFile;
    private final PurchaseJournal purchaseJournal;
    private final Map<UUID, PublishedMusic> publishedMusicCache = new ConcurrentHashMap<>();
    private final Map<UUID, List<PublishedMusic>> authorMusicCache = new ConcurrentHashMap<>();
    private final ConcurrentMap<UUID, Double> pendingRevenue = new ConcurrentHashMap<>();
    private final RevenueClaim revenueClaim = new RevenueClaim(pendingRevenue);

    public static PublishedMusicManager getInstance() {
        if (instance == null) {
            synchronized (LOCK) {
                if (instance == null) {
                    instance = new PublishedMusicManager();
                }
            }
        }
        return instance;
    }

    public static PublishedMusicManager getExistingInstance() {
        return instance;
    }

    private PublishedMusicManager() {
        this.publishedFolder = resolvePublishedFolder(MusicBox.getInstance());
        ensurePublishedFolder();
        this.revenueFile = new File(MusicBox.getInstance().getDataFolder(), "pending_revenue.yml");
        this.purchaseJournal = new PurchaseJournal(MusicBox.getInstance().getDataFolder().toPath()
                .resolve(PurchaseJournal.DIRECTORY));
        loadAllPublishedMusic();
        loadPendingRevenue();
    }

    public static File resolvePublishedFolder(MusicBox plugin) {
        MusicBoxConfig config = plugin.getConfigObject();
        String folderName = config != null && config.getStorage() != null
                ? config.getStorage().getPublishedMusicFolder()
                : "PublishedMusic";
        if (folderName == null || folderName.trim().isEmpty()) {
            folderName = "PublishedMusic";
        }
        File folder = new File(folderName.trim());
        if (folder.isAbsolute()) {
            return folder;
        }
        return new File(plugin.getDataFolder(), folderName.trim());
    }

    private void ensurePublishedFolder() {
        if (!publishedFolder.exists() && !publishedFolder.mkdirs()) {
            MusicBox.getInstance().getLogger().warning(LogLocale.text(MusicBox.getInstance(),
                    "Could not create the published music folder: " + publishedFolder.getAbsolutePath(),
                    "无法创建发布音乐目录: " + publishedFolder.getAbsolutePath()));
        }
    }

    private void loadPendingRevenue() {
        if (!revenueFile.exists()) {
            return;
        }
        try {
            YamlConfiguration config = YamlConfiguration.loadConfiguration(revenueFile);
            for (String key : config.getKeys(false)) {
                try {
                    UUID uuid = UUID.fromString(key);
                    double amount = config.getDouble(key, 0);
                    if (amount > 0) {
                        pendingRevenue.put(uuid, amount);
                    }
                } catch (IllegalArgumentException e) {
                    MusicBox.getInstance().getLogger().warning(LogLocale.text(MusicBox.getInstance(),
                            "Skipping invalid revenue UUID: " + key,
                            "跳过无效的收入UUID: " + key));
                }
            }
        } catch (Exception e) {
            MusicBox.getInstance().getLogger().log(Level.WARNING, LogLocale.text(MusicBox.getInstance(),
                    "Failed to load pending revenue data",
                    "加载待领取收入数据失败"), e);
        }
    }

    // synchronized because purchases run async while claims run on the server thread, and both
    // call this; write-then-rename because config.save() truncates in place. Interleaved, the two
    // produced a half-written file that loadPendingRevenue() swallows as a WARNING and starts from
    // an empty map -- silently zeroing money authors are owed. savePublishedMusicSync in this same
    // class already synchronizes, so this was an omission rather than a trade-off.
    private synchronized void savePendingRevenue() {
        File tmp = new File(revenueFile.getParentFile(), revenueFile.getName() + ".tmp");
        try {
            YamlConfiguration config = new YamlConfiguration();
            for (Map.Entry<UUID, Double> entry : pendingRevenue.entrySet()) {
                if (entry.getValue() > 0) {
                    config.set(entry.getKey().toString(), entry.getValue());
                }
            }
            config.save(tmp);
            try {
                Files.move(tmp.toPath(), revenueFile.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                        java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException e) {
                Files.move(tmp.toPath(), revenueFile.toPath(),
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            MusicBox.getInstance().getLogger().log(Level.WARNING, LogLocale.text(MusicBox.getInstance(),
                    "Failed to save pending revenue data",
                    "保存待领取收入数据失败"), e);
            tmp.delete();
            throw new java.io.UncheckedIOException(e);
        }
    }

    public void loadAllPublishedMusic() {
        this.publishedFolder = resolvePublishedFolder(MusicBox.getInstance());
        ensurePublishedFolder();
        publishedMusicCache.clear();
        authorMusicCache.clear();
        invalidateAvailableCache();

        File[] authorFolders = publishedFolder.listFiles(File::isDirectory);
        if (authorFolders == null) {
            return;
        }

        for (File authorFolder : authorFolders) {
            try {
                UUID authorUUID = UUID.fromString(authorFolder.getName());
                loadAuthorPublishedMusic(authorUUID);
            } catch (IllegalArgumentException e) {
                MusicBox.getInstance().getLogger().warning(LogLocale.text(MusicBox.getInstance(),
                        "Skipping invalid author folder: " + authorFolder.getName(),
                        "跳过无效的作者文件夹: " + authorFolder.getName()));
            }
        }
    }

    public void loadAuthorPublishedMusic(UUID authorUUID) {
        File authorFolder = new File(publishedFolder, authorUUID.toString());
        if (!authorFolder.exists() || !authorFolder.isDirectory()) {
            return;
        }

        List<PublishedMusic> musicList = Collections.synchronizedList(new ArrayList<>());
        File[] musicFiles = authorFolder.listFiles((dir, name) -> name.endsWith(".yml"));

        if (musicFiles != null) {
            for (File musicFile : musicFiles) {
                try {
                    YamlConfiguration config = YamlConfiguration.loadConfiguration(musicFile);
                    PublishedMusic published = PublishedMusic.fromConfig(config);
                    if (published != null) {
                        musicList.add(published);
                        publishedMusicCache.put(published.getUniqueId(), published);
                    }
                } catch (Exception e) {
                    MusicBox.getInstance().getLogger().log(Level.WARNING,
                            LogLocale.text(MusicBox.getInstance(),
                                    "Failed to load published music: " + musicFile.getName(),
                                    "加载发布音乐失败: " + musicFile.getName()), e);
                }
            }
        }

        authorMusicCache.put(authorUUID, musicList);
        invalidateAvailableCache();
    }

    public PublishResult publishMusic(PlayerMusic music, double price, Player publisher) {
        return publishMusic(music, price, publisher, music == null ? "" : music.getDescription());
    }

    public PublishResult publishMusic(PlayerMusic music, double price, Player publisher, String description) {
        if (music == null) {
            return PublishResult.FAILED;
        }

        if (publisher == null || !music.getAuthorUUID().equals(publisher.getUniqueId())) {
            return PublishResult.FAILED;
        }

        if (!Double.isFinite(price) || price < 0) {
            return PublishResult.INVALID_PRICE;
        }

        double minPrice = MusicBox.getInstance().getConfigObject().getPublishConfig().getMinPrice();
        double maxPrice = MusicBox.getInstance().getConfigObject().getPublishConfig().getMaxPrice();

        if (price < minPrice || price > maxPrice) {
            return PublishResult.PRICE_OUT_OF_RANGE;
        }

        PublishedMusic published = findByOriginalMusicId(music.getAuthorUUID(), music.getUniqueId());
        boolean isNewListing = false;
        if (published == null) {
            published = new PublishedMusic(music, price);
            isNewListing = true;
        } else {
            published.updateFromMusic(music);
            published.setPrice(price);
            published.setAvailable(true);
        }
        published.setDescription(description == null ? "" : description);

        // Review flow: with requireApproval on, a fresh listing and a rejected one being
        // resubmitted both land in PENDING; a listing already in review stays PENDING. With
        // approval off, everything is APPROVED immediately (legacy behavior).
        boolean requireApproval = MusicBox.getInstance().getConfigObject().getPublishConfig().isRequireApproval();
        if (requireApproval && (isNewListing || published.getStatus() == PublishedMusic.PublishedMusicStatus.REJECTED)) {
            published.setStatus(PublishedMusic.PublishedMusicStatus.PENDING);
        } else if (!requireApproval) {
            published.setStatus(PublishedMusic.PublishedMusicStatus.APPROVED);
        }

        publishedMusicCache.put(published.getUniqueId(), published);
        List<PublishedMusic> authorList = authorMusicCache.computeIfAbsent(
                music.getAuthorUUID(), k -> Collections.synchronizedList(new ArrayList<>()));
        if (isNewListing) {
            authorList.add(published);
        } else {
            UUID publishedId = published.getUniqueId();
            authorList.removeIf(p -> p.getUniqueId().equals(publishedId));
            authorList.add(published);
        }
        savePublishedMusic(published);

        return PublishResult.SUCCESS;
    }

    private PublishedMusic findByOriginalMusicId(UUID authorUUID, UUID originalMusicId) {
        if (authorUUID == null || originalMusicId == null) {
            return null;
        }

        return getPublishedByAuthor(authorUUID).stream()
                .filter(p -> originalMusicId.equals(p.getOriginalMusicId()))
                .findFirst()
                .orElse(null);
    }

    public boolean unpublishMusic(UUID publishedId, UUID requesterUUID) {
        PublishedMusic published = publishedMusicCache.get(publishedId);
        if (published == null) {
            return false;
        }

        if (!published.getAuthorUUID().equals(requesterUUID)) {
            return false;
        }


        published.setAvailable(false);
        savePublishedMusic(published);

        return true;
    }

    // Called when a player deletes a source PlayerMusic: the listing that pointed at it must go
    // too, otherwise the dangling originalMusicId makes the author-claim flow silently rebuild a
    // fresh copy and leave the stale listing forever.
    public void onSourceMusicDeleted(UUID authorUUID, UUID originalMusicId) {
        PublishedMusic published = findByOriginalMusicId(authorUUID, originalMusicId);
        if (published != null) {
            deletePublishedMusic(published.getUniqueId(), authorUUID);
        }
    }

    public boolean republishMusic(UUID publishedId, UUID requesterUUID) {
        PublishedMusic published = publishedMusicCache.get(publishedId);
        if (published == null) {
            return false;
        }

        if (!published.getAuthorUUID().equals(requesterUUID)) {
            return false;
        }

        // With approval on, a rejected listing going back on sale must pass review again;
        // an already-approved listing simply goes back on sale as before.
        boolean requireApproval = MusicBox.getInstance().getConfigObject().getPublishConfig().isRequireApproval();
        if (requireApproval && !published.isApproved()) {
            published.setStatus(PublishedMusic.PublishedMusicStatus.PENDING);
        }

        published.setAvailable(true);
        savePublishedMusic(published);

        return true;
    }

    public boolean updatePublishedMusic(UUID publishedId, PlayerMusic music, UUID requesterUUID) {
        PublishedMusic published = publishedMusicCache.get(publishedId);
        if (published == null) {
            return false;
        }

        if (!published.getAuthorUUID().equals(requesterUUID)) {
            return false;
        }

        published.updateFromMusic(music);
        savePublishedMusic(published);

        return true;
    }

    public boolean updatePrice(UUID publishedId, double newPrice, UUID requesterUUID) {
        PublishedMusic published = publishedMusicCache.get(publishedId);
        if (published == null) {
            return false;
        }

        if (!published.getAuthorUUID().equals(requesterUUID)) {
            return false;
        }

        double minPrice = MusicBox.getInstance().getConfigObject().getPublishConfig().getMinPrice();
        double maxPrice = MusicBox.getInstance().getConfigObject().getPublishConfig().getMaxPrice();

        if (!Double.isFinite(newPrice) || newPrice < 0 || newPrice < minPrice || newPrice > maxPrice) {
            return false;
        }

        published.setPrice(newPrice);
        savePublishedMusic(published);

        return true;
    }

    public record PurchaseAttempt(PurchaseResult result, Transaction transaction) {
        private PurchaseAttempt(PurchaseResult result) {
            this(result, null);
        }
    }

    public PurchaseAttempt purchaseMusic(UUID publishedId, Player buyer, double price) {
        PublishedMusic published = publishedMusicCache.get(publishedId);
        if (published == null) {
            return new PurchaseAttempt(PurchaseResult.NOT_FOUND);
        }
        if (!published.isAvailable()) {
            return new PurchaseAttempt(PurchaseResult.NOT_AVAILABLE);
        }
        if (published.getAuthorUUID().equals(buyer.getUniqueId())) {
            return new PurchaseAttempt(canClaimOwnMusic(published, buyer)
                    ? PurchaseResult.AUTHOR_CLAIM : PurchaseResult.OWN_MUSIC);
        }
        if (!Double.isFinite(price) || price < 0) {
            return new PurchaseAttempt(PurchaseResult.PAYMENT_FAILED);
        }
        if (price != published.getPrice()) {
            return new PurchaseAttempt(PurchaseResult.PAYMENT_FAILED);
        }
        if (EconomyUtils.cannotBuy(buyer, price)) {
            return new PurchaseAttempt(PurchaseResult.NO_MONEY);
        }

        double amount = EconomyUtils.isDisabled() ? 0 : price;
        double tax = MusicBox.getInstance().getConfigObject().getPublishConfig().getTaxRate();
        double revenue = amount * (1 - tax);
        if (!Double.isFinite(revenue) || revenue < 0 || revenue > amount) {
            return new PurchaseAttempt(PurchaseResult.PAYMENT_FAILED);
        }
        Transaction transaction = new Transaction(UUID.randomUUID(), publishedId, buyer.getUniqueId(),
                published.getAuthorUUID(), amount, revenue, null, Phase.DEBIT_PENDING);
        if (!writePurchase(transaction)) {
            return new PurchaseAttempt(PurchaseResult.PAYMENT_FAILED);
        }
        try {
            if (amount > 0 && !EconomyUtils.withdrawRequired(buyer, amount)) {
                writePurchase(transaction.withPhase(Phase.DECLINED));
                return new PurchaseAttempt(PurchaseResult.PAYMENT_FAILED);
            }
        } catch (RuntimeException failure) {
            logPurchaseFailure(transaction, failure);
            return new PurchaseAttempt(PurchaseResult.PAYMENT_FAILED, transaction);
        }

        Transaction paid = transaction.withPhase(Phase.PAID);
        return writePurchase(paid) ? new PurchaseAttempt(PurchaseResult.SUCCESS, paid)
                : new PurchaseAttempt(PurchaseResult.PAYMENT_FAILED, transaction);
    }

    public boolean writePurchase(Transaction transaction) {
        try {
            purchaseJournal.write(transaction);
            return true;
        } catch (IOException | RuntimeException failure) {
            logPurchaseFailure(transaction, failure);
            return false;
        }
    }

    public Transaction getPurchase(UUID id) throws IOException {
        return purchaseJournal.read(id);
    }

    public synchronized void deferRefund(Transaction transaction) {
        try {
            Transaction current = getPurchase(transaction.id());
            if (current.phase() == Phase.PAID && writePurchase(current.withPhase(Phase.REFUND_DUE))) {
                MusicBox.getInstance().getLogger().warning("Purchase " + transaction.id()
                        + " needs a refund after an unsuccessful delivery.");
            }
        } catch (IOException failure) {
            logPurchaseFailure(transaction, failure);
        }
    }

    public synchronized boolean refundPurchase(Transaction transaction, Player player) {
        if (!transaction.buyer().equals(player.getUniqueId())) {
            return false;
        }
        Transaction current;
        try {
            current = getPurchase(transaction.id());
        } catch (IOException failure) {
            logPurchaseFailure(transaction, failure);
            return false;
        }
        if (current.phase() != transaction.phase()
                || (current.phase() != Phase.PAID && current.phase() != Phase.REFUND_DUE)) {
            return false;
        }
        if (current.amount() == 0) {
            return writePurchase(current.withPhase(Phase.REFUNDED));
        }
        if (!writePurchase(current.withPhase(Phase.REFUND_PENDING))) {
            return false;
        }
        try {
            boolean refunded = EconomyUtils.depositPlayer(player, current.amount());
            boolean saved = writePurchase(current.withPhase(refunded ? Phase.REFUNDED : Phase.REFUND_DUE));
            return refunded && saved;
        } catch (RuntimeException failure) {
            logPurchaseFailure(current, failure);
            return false;
        }
    }

    private void logPurchaseFailure(Transaction transaction, Throwable failure) {
        MusicBox.getInstance().getLogger().log(Level.SEVERE,
                "Purchase " + transaction.id() + " requires review. Buyer=" + transaction.buyer()
                        + ", amount=" + transaction.amount() + ", phase=" + transaction.phase(), failure);
    }

    public boolean recordAuthorClaim(UUID publishedId, Player buyer) {
        PublishedMusic published = publishedMusicCache.get(publishedId);
        if (published == null || buyer == null) {
            return false;
        }
        if (!published.isAvailable() || !buyer.getUniqueId().equals(published.getAuthorUUID())) {
            return false;
        }
        if (!canClaimOwnMusic(published, buyer)) {
            return false;
        }
        published.addAuthorClaim(buyer.getUniqueId());
        if (!savePublishedMusicSync(published)) {
            published.removeAuthorClaim(buyer.getUniqueId());
            return false;
        }
        return true;
    }

    public void rollbackAuthorClaim(UUID publishedId, Player buyer) {
        PublishedMusic published = publishedMusicCache.get(publishedId);
        if (published == null || buyer == null) {
            return;
        }
        published.removeAuthorClaim(buyer.getUniqueId());
        savePublishedMusicSync(published);
    }

    public boolean canClaimOwnMusic(PublishedMusic published, Player buyer) {
        if (published == null || buyer == null || !buyer.getUniqueId().equals(published.getAuthorUUID())) {
            return false;
        }
        MusicBoxConfig.PublishConfig publishConfig = MusicBox.getInstance().getConfigObject().getPublishConfig();
        if (!publishConfig.isAllowAuthorClaimOwnMusic()) {
            return false;
        }
        return !publishConfig.isAuthorClaimOwnMusicOnce() || !published.hasAuthorClaim(buyer.getUniqueId());
    }

    /** Records proceeds after the purchased copy has been saved and handed to the player. */
    public synchronized boolean recordSuccessfulPurchase(Transaction transaction) {
        try {
            if (getPurchase(transaction.id()).phase() != Phase.DELIVERED) {
                return false;
            }
        } catch (IOException failure) {
            logPurchaseFailure(transaction, failure);
            return false;
        }
        Transaction delivered = transaction.withPhase(Phase.ACCOUNTING_PENDING);
        if (!writePurchase(delivered)) {
            return false;
        }

        UUID author = delivered.author();
        if (delivered.authorRevenue() > 0) {
            Double previous = pendingRevenue.get(author);
            pendingRevenue.merge(author, delivered.authorRevenue(), Double::sum);
            try {
                savePendingRevenue();
            } catch (java.io.UncheckedIOException failure) {
                if (previous == null) {
                    pendingRevenue.remove(author);
                } else {
                    pendingRevenue.put(author, previous);
                }
                logPurchaseFailure(delivered, failure);
                return false;
            }
        }

        if (!writePurchase(delivered.withPhase(Phase.REVENUE_RECORDED))) {
            return false;
        }
        PublishedMusic published = publishedMusicCache.get(delivered.listing());
        if (published != null) {
            published.addSale();
            published.addRevenue(delivered.authorRevenue());
            if (!savePublishedMusicSync(published)) {
                return false;
            }
        }
        return writePurchase(delivered.withPhase(Phase.COMPLETE));
    }

    private synchronized boolean savePublishedMusicSync(PublishedMusic published) {
        invalidateAvailableCache();
        if (publishedMusicCache.get(published.getUniqueId()) != published) {
            return false;
        }
        java.nio.file.Path target = getPublishedMusicFile(published).toPath();
        try {
            Files.createDirectories(target.getParent());
            java.nio.file.Path temp = Files.createTempFile(target.getParent(), "listing-", ".tmp");
            try {
                published.toConfig().save(temp.toFile());
                Files.move(temp, target, java.nio.file.StandardCopyOption.ATOMIC_MOVE,
                        java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temp);
            }
            return true;
        } catch (IOException e) {
            MusicBox.getInstance().getLogger().log(Level.SEVERE,
                    "Failed to save published music: " + published.getName(), e);
            return false;
        }
    }

    public synchronized double claimRevenue(Player player) {
        UUID playerUUID = player.getUniqueId();
        RevenueClaim.Result result = revenueClaim.claim(playerUUID,
                amount -> EconomyUtils.depositPlayer(player, amount), this::savePendingRevenue);
        if (result.status() == RevenueClaim.Status.INVALID) {
            MusicBox.getInstance().getLogger().severe(LogLocale.text(MusicBox.getInstance(),
                    "Refusing to claim invalid revenue, record kept: UUID="
                            + playerUUID + ", amount=" + result.amount(),
                    "拒绝领取无效收入，记录已保留: UUID="
                            + playerUUID + ", amount=" + result.amount()));
        } else if (result.status() == RevenueClaim.Status.UNCERTAIN) {
            // The current file format cannot persist the quarantine separately from the balance.
            // An operator must reconcile this account before restarting the server.
            MusicBox.getInstance().getLogger().log(Level.SEVERE,
                    LogLocale.text(MusicBox.getInstance(),
                            "Revenue payout outcome is uncertain; the balance is kept and claims for this UUID are frozen; "
                                    + "automatic retry is disabled, reconcile manually before restarting "
                                    + "(the frozen state lasts only for this run): UUID=" + playerUUID + ", amount=" + result.amount(),
                            "收入支付结果不确定，余额已保留并冻结此UUID的领取；禁止自动重试，请在重启前人工核账"
                                    + "（冻结状态仅在本次运行有效）: UUID=" + playerUUID + ", amount=" + result.amount()),
                    result.paymentFailure());
        }
        if (result.persistenceFailure() != null) {
            MusicBox.getInstance().getLogger().log(Level.SEVERE,
                    LogLocale.text(MusicBox.getInstance(),
                            "Failed to save the revenue claim state; payout status=" + result.status()
                                    + "; the paid amount will not be re-added to the pending balance: UUID="
                                    + playerUUID + ", amount=" + result.amount(),
                            "收入领取状态保存失败，支付状态=" + result.status() + "；已支付金额不会重新加入待领取余额: UUID="
                                    + playerUUID + ", amount=" + result.amount()), result.persistenceFailure());
        }
        return result.paidAmount();
    }

    public double getPendingRevenue(UUID playerUUID) {
        return pendingRevenue.getOrDefault(playerUUID, 0.0);
    }

    public PublishedMusic getPublishedMusic(UUID id) {
        return publishedMusicCache.get(id);
    }

    public List<PublishedMusic> getPublishedByAuthor(UUID authorUUID) {
        return new ArrayList<>(authorMusicCache.getOrDefault(authorUUID, new ArrayList<>()));
    }

    // Available listings sorted by sales (desc), cached unmodifiable and rebuilt only when
    // listings change (publish/unpublish/delete/purchase), so the shop GUI does not re-filter
    // and re-sort the whole catalog on the main thread on every open / page refresh.
    private volatile List<PublishedMusic> sortedAvailableCache;

    public List<PublishedMusic> getAvailableSortedBySales() {
        List<PublishedMusic> cached = sortedAvailableCache;
        if (cached != null) {
            return cached;
        }
        cached = Collections.unmodifiableList(publishedMusicCache.values().stream()
                .filter(p -> p.isAvailable() && p.isApproved())
                .sorted(Comparator.comparingInt(PublishedMusic::getSalesCount).reversed())
                .collect(Collectors.toList()));
        sortedAvailableCache = cached;
        return cached;
    }

    private void invalidateAvailableCache() {
        sortedAvailableCache = null;
    }

    public List<PublishedMusic> getAvailablePublished() {
        return new ArrayList<>(getAvailableSortedBySales());
    }

    public List<PublishedMusic> searchPublished(String query) {
        String lowerQuery = query.toLowerCase();
        return getAvailableSortedBySales().stream()
                .filter(p -> p.getName().toLowerCase().contains(lowerQuery) ||
                        p.getAuthor().toLowerCase().contains(lowerQuery))
                .collect(Collectors.toList());
    }

    // Everything still waiting for a decision, oldest first, for the review command/GUI.
    public List<PublishedMusic> getPendingPublished() {
        return publishedMusicCache.values().stream()
                .filter(PublishedMusic::isPending)
                .sorted(Comparator.comparingLong(PublishedMusic::getPublishedAt))
                .collect(Collectors.toList());
    }

    public boolean approveMusic(UUID publishedId) {
        PublishedMusic published = publishedMusicCache.get(publishedId);
        if (published == null) {
            return false;
        }
        published.setStatus(PublishedMusic.PublishedMusicStatus.APPROVED);
        // Availability stays the author's call: publishMusic already set it, and forcing it here
        // re-lists a submission the author withdrew while it sat in the review queue.
        savePublishedMusic(published);
        notifyAuthor(published, Lang.PUBLISH_APPROVED_NOTICE);
        return true;
    }

    public boolean rejectMusic(UUID publishedId) {
        PublishedMusic published = publishedMusicCache.get(publishedId);
        if (published == null) {
            return false;
        }
        published.setStatus(PublishedMusic.PublishedMusicStatus.REJECTED);
        published.setAvailable(false);
        savePublishedMusic(published);
        notifyAuthor(published, Lang.PUBLISH_REJECTED_NOTICE);
        return true;
    }

    // Notifies the author when online; offline authors see the result next time they manage
    // the listing. Approval/rejection never blocks on player presence.
    private void notifyAuthor(PublishedMusic published, Lang message) {
        if (published == null) {
            return;
        }
        Player author = Bukkit.getPlayer(published.getAuthorUUID());
        if (author != null) {
            com.huidu.musicboxplus.common.utils.scheduler.Scheduler.entity(author, () -> {
                if (author.isOnline()) {
                    MessageUtils.send(author, message, "{name}", published.getName());
                }
            });
        }
    }

    private void savePublishedMusic(PublishedMusic published) {
        invalidateAvailableCache();
        com.huidu.musicboxplus.common.utils.AsyncTaskManager.runAsync(() -> savePublishedMusicSync(published));
    }

    public boolean deletePublishedMusic(UUID publishedId, UUID requesterUUID) {
        PublishedMusic published = publishedMusicCache.get(publishedId);
        if (published == null) {
            return false;
        }

        if (!published.getAuthorUUID().equals(requesterUUID)) {
            return false;
        }

        try {
            synchronized (this) {
                File musicFile = getPublishedMusicFile(published);
                Files.deleteIfExists(musicFile.toPath());

                publishedMusicCache.remove(publishedId);
                invalidateAvailableCache();

                List<PublishedMusic> authorList = authorMusicCache.get(published.getAuthorUUID());
                if (authorList != null) {
                    authorList.removeIf(p -> p.getUniqueId().equals(publishedId));
                    if (authorList.isEmpty()) {
                        authorMusicCache.remove(published.getAuthorUUID());
                    }
                }

                File authorFolder = getAuthorFolder(published.getAuthorUUID());
                File[] remainingFiles = authorFolder.listFiles();
                if (remainingFiles != null && remainingFiles.length == 0) {
                    Files.deleteIfExists(authorFolder.toPath());
                }
            }
            return true;
        } catch (IOException | SecurityException e) {
            MusicBox.getInstance().getLogger().log(Level.WARNING,
                    "Failed to delete published music: " + published.getName(), e);
            return false;
        }
    }

    private File getAuthorFolder(UUID authorUUID) {
        return new File(publishedFolder, authorUUID.toString());
    }

    private File getPublishedMusicFile(PublishedMusic published) {
        return new File(getAuthorFolder(published.getAuthorUUID()), published.getUniqueId().toString() + ".yml");
    }

    public enum PublishResult {
        SUCCESS,
        FAILED,
        INVALID_PRICE,
        PRICE_OUT_OF_RANGE
    }

    public enum PurchaseResult {
        SUCCESS,
        AUTHOR_CLAIM,
        NOT_FOUND,
        NOT_AVAILABLE,
        OWN_MUSIC,
        NO_MONEY,
        PAYMENT_FAILED
    }

    public void shutdown() {
        try {
            savePendingRevenue();
        } catch (java.io.UncheckedIOException ignored) {
            // The persistence method already logged the failure.
        }
        publishedMusicCache.clear();
        authorMusicCache.clear();
        pendingRevenue.clear();
        synchronized (LOCK) {
            if (instance == this) {
                instance = null;
            }
        }
    }
}
