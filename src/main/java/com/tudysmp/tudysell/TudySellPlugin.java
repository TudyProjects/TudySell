package com.tudysmp.tudysell;

import com.tudysmp.tudysell.storage.StorageFactory;
import com.tudysmp.tudysell.storage.StorageProvider;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.DecimalFormat;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@SuppressWarnings("UnstableApiUsage")
public final class TudySellPlugin extends JavaPlugin implements TabExecutor, Listener {

    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final DecimalFormat FMT = new DecimalFormat("#,##0.##");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
            .withZone(ZoneId.systemDefault());

    private static final class SellHolder implements InventoryHolder {
        private Inventory inventory;
        void setInventory(Inventory inventory) { this.inventory = inventory; }
        @Override public @NotNull Inventory getInventory() { return inventory; }
    }

    private static final class HistoryHolder implements InventoryHolder {
        final String targetName;
        final List<StorageProvider.SaleRecord> records;
        final int page;
        Inventory inventory;

        HistoryHolder(String targetName, List<StorageProvider.SaleRecord> records, int page) {
            this.targetName = targetName;
            this.records = records;
            this.page = page;
        }

        @Override public @NotNull Inventory getInventory() { return inventory; }
    }

    private StorageProvider storageProvider;
    private YamlConfiguration messagesConfig;
    private Object economyProvider;
    private Method depositMethod;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getConfig().options().copyDefaults(true);
        saveConfig();
        reloadMessages();
        setupEconomy();

        this.storageProvider = StorageFactory.create(this, "data/tudysell.db");
        this.storageProvider.init();

        getServer().getPluginManager().registerEvents(this, this);

        for (String cmdName : List.of("sell", "hepsinisat", "satisgecmisi", "tudysell")) {
            PluginCommand cmd = getCommand(cmdName);
            if (cmd != null) {
                cmd.setExecutor(this);
                cmd.setTabCompleter(this);
            }
        }

                new com.tudysmp.tudysell.util.UpdateChecker(this).checkAsync();
getComponentLogger().info(Component.text("TudySell başarıyla yüklendi! (Depolama: SQLite)", NamedTextColor.AQUA));
    }

    @Override
    public void onDisable() {
        if (storageProvider != null) {
            storageProvider.shutdown();
        }
    }

    private void reloadMessages() {
        ensureLocaleFile("en");
        ensureLocaleFile("tr");
        String locale = getConfig().getString("locale", "en").trim().toLowerCase(Locale.ROOT);
        Path path = getDataPath().resolve("locale").resolve("messages_" + locale + ".yml");
        if (!Files.isRegularFile(path)) {
            path = getDataPath().resolve("locale").resolve("messages_en.yml");
        }
        this.messagesConfig = YamlConfiguration.loadConfiguration(path.toFile());
    }

    private void ensureLocaleFile(String code) {
        String resource = "locale/messages_" + code + ".yml";
        Path path = getDataPath().resolve("locale").resolve("messages_" + code + ".yml");
        if (!Files.isRegularFile(path)) {
            try {
                if (getResource(resource) != null) {
                    saveResource(resource, false);
                }
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private void setupEconomy() {
        try {
            Class<?> ecoClass = Class.forName("net.milkbowl.vault.economy.Economy");
            RegisteredServiceProvider<?> rsp = Bukkit.getServicesManager().getRegistration(ecoClass);
            if (rsp != null) {
                this.economyProvider = rsp.getProvider();
                this.depositMethod = ecoClass.getMethod("depositPlayer", OfflinePlayer.class, double.class);
            }
        } catch (ClassNotFoundException | NoSuchMethodException ignored) {
        }
    }

    private double getUnitWorth(Material material) {
        Plugin worthPlugin = Bukkit.getPluginManager().getPlugin("TudyWorth");
        if (worthPlugin == null || !worthPlugin.isEnabled()) {
            return 1.0;
        }
        try {
            Method m = worthPlugin.getClass().getMethod("getUnitWorth", Material.class);
            Object res = m.invoke(worthPlugin, material);
            return res instanceof Number n ? n.doubleValue() : 0.0;
        } catch (ReflectiveOperationException ignored) {
            return 0.0;
        }
    }

    private void deposit(OfflinePlayer player, double amount) {
        if (economyProvider == null) setupEconomy();
        if (economyProvider == null || depositMethod == null || amount <= 0.0) return;
        try {
            depositMethod.invoke(economyProvider, player, amount);
        } catch (ReflectiveOperationException ignored) {
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSellOverride(PlayerCommandPreprocessEvent event) {
        String cmd = event.getMessage().trim().split("\\s+", 2)[0].toLowerCase(Locale.ROOT);
        if (cmd.equals("/sell") || cmd.equals("/satis") || cmd.equals("/sat")) {
            event.setMessage("/tudysell:sell");
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getInventory().getHolder() instanceof HistoryHolder) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onHistoryClick(InventoryClickEvent event) {
        if (!(event.getInventory().getHolder() instanceof HistoryHolder holder)) {
            return;
        }
        event.setCancelled(true);
        if (!(event.getWhoClicked() instanceof Player player)) return;
        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(event.getInventory())) return;

        int slot = event.getSlot();
        if (slot == 45 && holder.page > 0) {
            openHistoryGui(player, holder.targetName, holder.records, holder.page - 1);
        } else if (slot == 53) {
            int totalPages = Math.max(1, (int) Math.ceil(holder.records.size() / 45.0));
            if (holder.page + 1 < totalPages) {
                openHistoryGui(player, holder.targetName, holder.records, holder.page + 1);
            }
        }
    }

    @EventHandler
    public void onClose(InventoryCloseEvent event) {
        if (!(event.getInventory().getHolder() instanceof SellHolder)) return;
        if (!(event.getPlayer() instanceof Player player)) return;

        Inventory inv = event.getInventory();
        double totalMoney = 0.0;
        int totalItems = 0;
        Map<Material, Integer> soldCounts = new LinkedHashMap<>();

        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack item = inv.getItem(i);
            if (item == null || item.getType().isAir()) continue;
            double unit = getUnitWorth(item.getType());
            if (unit > 0.0) {
                totalMoney += unit * item.getAmount();
                totalItems += item.getAmount();
                soldCounts.merge(item.getType(), item.getAmount(), Integer::sum);
                inv.setItem(i, null);
            } else {
                inv.setItem(i, null);
                Map<Integer, ItemStack> overflow = player.getInventory().addItem(item);
                for (ItemStack drop : overflow.values()) {
                    player.getWorld().dropItemNaturally(player.getLocation(), drop);
                }
            }
        }

        if (totalItems > 0 && totalMoney > 0.0) {
            finishSale(player, soldCounts, totalItems, totalMoney);
        } else {
            send(player, "nothing-sold");
        }
    }

    private void openSellAllConfirmDialog(Player player) {
        PlayerInventory inv = player.getInventory();
        int previewItems = 0;
        double previewMoney = 0.0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack item = inv.getItem(slot);
            if (item == null || item.getType().isAir()) continue;
            double unit = getUnitWorth(item.getType());
            if (unit > 0.0) {
                previewItems += item.getAmount();
                previewMoney += unit * item.getAmount();
            }
        }

        if (previewItems <= 0 || previewMoney <= 0.0) {
            send(player, "nothing-sold");
            return;
        }

        ActionButton yesBtn = ActionButton.builder(MM.deserialize(messagesConfig.getString("dialog.yes-button", "<green>Yes</green>")))
                .width(140)
                .action(DialogAction.customClick((view, aud) -> {
                    if (aud instanceof Player p) {
                        p.getScheduler().run(this, t -> {
                            p.closeDialog();
                            executeSellAll(p);
                        }, null);
                    }
                }, ClickCallback.Options.builder().uses(1).build()))
                .build();

        ActionButton noBtn = ActionButton.builder(MM.deserialize(messagesConfig.getString("dialog.no-button", "<red>No</red>")))
                .width(140)
                .action(DialogAction.customClick((view, aud) -> {
                    if (aud instanceof Player p) {
                        p.getScheduler().run(this, t -> p.closeDialog(), null);
                    }
                }, ClickCallback.Options.builder().uses(1).build()))
                .build();

        Component body = MM.deserialize(
                messagesConfig.getString("dialog.sell-all-body",
                        "<gray>Are you sure you want to sell <white><count></white> items from your inventory (excluding armor) for <aqua>$<total></aqua>?</gray>"),
                Placeholder.unparsed("count", String.valueOf(previewItems)),
                Placeholder.unparsed("total", formatShort(previewMoney))
        );

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(MM.deserialize(messagesConfig.getString("dialog.sell-all-title", "<white>ꜱᴇʟʟ ᴀʟʟ ɪɴᴠᴇɴᴛᴏʀʏ</white>")))
                        .canCloseWithEscape(true)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(body)))
                        .build())
                .type(DialogType.confirmation(yesBtn, noBtn))
        );
        player.showDialog(dialog);
    }

    private void executeSellAll(Player player) {
        PlayerInventory inv = player.getInventory();
        double totalMoney = 0.0;
        int totalItems = 0;
        Map<Material, Integer> soldCounts = new LinkedHashMap<>();

        // Slots 0..35 are storage + hotbar; armor slots (36..39) and offhand (40) are untouched
        for (int slot = 0; slot < 36; slot++) {
            ItemStack item = inv.getItem(slot);
            if (item == null || item.getType().isAir()) continue;
            double unit = getUnitWorth(item.getType());
            if (unit > 0.0) {
                totalMoney += unit * item.getAmount();
                totalItems += item.getAmount();
                soldCounts.merge(item.getType(), item.getAmount(), Integer::sum);
                inv.setItem(slot, null);
            }
        }

        if (totalItems > 0 && totalMoney > 0.0) {
            finishSale(player, soldCounts, totalItems, totalMoney);
        } else {
            send(player, "nothing-sold");
        }
    }

    private void finishSale(Player player, Map<Material, Integer> soldCounts, int totalItems, double totalMoney) {
        deposit(player, totalMoney);

        Material primaryMat = soldCounts.keySet().stream().findFirst().orElse(Material.CHEST);
        String summary = buildSummary(soldCounts);
        storageProvider.insertSale(
                player.getUniqueId(),
                player.getName(),
                primaryMat.name(),
                totalItems,
                totalMoney,
                summary,
                System.currentTimeMillis()
        );

        send(player, "sold-success",
                Placeholder.unparsed("count", String.valueOf(totalItems)),
                Placeholder.unparsed("total", formatShort(totalMoney)));

        if (getConfig().getBoolean("sounds.enabled", true)) {
            String sName = getConfig().getString("sounds.sold", "ENTITY_EXPERIENCE_ORB_PICKUP")
                    .trim().toLowerCase(Locale.ROOT).replace('_', '.');
            Sound sound = Registry.SOUNDS.get(NamespacedKey.minecraft(sName));
            if (sound != null) {
                player.playSound(player.getLocation(), sound,
                        (float) getConfig().getDouble("sounds.volume", 0.8),
                        (float) getConfig().getDouble("sounds.pitch", 1.2));
            }
        }
    }

    private String buildSummary(Map<Material, Integer> soldCounts) {
        StringBuilder sb = new StringBuilder();
        int shown = 0;
        for (Map.Entry<Material, Integer> entry : soldCounts.entrySet()) {
            if (shown > 0) sb.append(", ");
            sb.append(entry.getValue()).append("x ").append(formatMaterialName(entry.getKey()));
            shown++;
            if (shown >= 5) {
                int rest = soldCounts.size() - shown;
                if (rest > 0) sb.append(" +").append(rest).append(" tür");
                break;
            }
        }
        return sb.toString();
    }

    private void openSellGui(Player player) {
        int rows = Math.max(1, Math.min(6, getConfig().getInt("gui.rows", 5)));
        Component title = MM.deserialize(getConfig().getString("gui.title", "<gray>ꜱᴀᴛɪʟᴀᴄᴀᴋ ᴇşʏᴀʟᴀʀɪ ʙᴜʀᴀʏᴀ ᴋᴏʏ</gray>"));
        SellHolder holder = new SellHolder();
        Inventory inv = Bukkit.createInventory(holder, rows * 9, title);
        holder.setInventory(inv);
        player.openInventory(inv);
    }

    private void openHistoryGui(Player viewer, String targetName, List<StorageProvider.SaleRecord> records, int requestedPage) {
        int perPage = 45;
        int totalPages = Math.max(1, (int) Math.ceil(records.size() / (double) perPage));
        int page = Math.max(0, Math.min(requestedPage, totalPages - 1));

        Component title = MM.deserialize("<gray>ꜱᴀᴛɪş ɢᴇçᴍɪşɪ · <white>" + targetName + "</white> (" + (page + 1) + ")</gray>");
        HistoryHolder holder = new HistoryHolder(targetName, records, page);
        Inventory inv = Bukkit.createInventory(holder, 54, title);
        holder.inventory = inv;

        if (records.isEmpty()) {
            inv.setItem(22, createUiItem(Material.BARRIER, "<gray>Satış geçmişi boş</gray>",
                    List.of("<gray>Henüz kaydedilmiş satış bulunmuyor.</gray>")));
        } else {
            int start = page * perPage;
            int end = Math.min(records.size(), start + perPage);
            for (int i = start; i < end; i++) {
                StorageProvider.SaleRecord rec = records.get(i);
                Material mat = Material.matchMaterial(rec.iconMaterial());
                if (mat == null || !mat.isItem()) mat = Material.PAPER;
                String dateStr = DATE_FMT.format(Instant.ofEpochMilli(rec.soldAt()));
                List<String> lore = new ArrayList<>();
                lore.add("<gray>Kazanç: <aqua>$" + formatShort(rec.totalEarned()) + "</aqua></gray>");
                lore.add("<gray>Toplam Adet: <white>" + rec.totalItems() + "</white></gray>");
                lore.add("<gray>Tarih: <white>" + dateStr + "</white></gray>");
                lore.add("");
                lore.add("<gray>Eşyalar: <white>" + rec.summary() + "</white></gray>");
                inv.setItem(i - start, createUiItem(mat, "<white>Satış #" + rec.id() + "</white>", lore));
            }
        }

        ItemStack filler = createUiItem(Material.GRAY_STAINED_GLASS_PANE, "", List.of());
        for (int s = 45; s < 54; s++) inv.setItem(s, filler);

        if (page > 0) {
            inv.setItem(45, createUiItem(Material.ARROW, "<white>← Önceki Sayfa</white>", List.of()));
        }
        inv.setItem(49, createUiItem(Material.BOOK, "<aqua>Satış Geçmişi</aqua>",
                List.of("<gray>Oyuncu: <white>" + targetName + "</white></gray>",
                        "<gray>Toplam kayıt: <white>" + records.size() + "</white></gray>")));
        if (page + 1 < totalPages) {
            inv.setItem(53, createUiItem(Material.ARROW, "<white>Sonraki Sayfa →</white>", List.of()));
        }

        viewer.openInventory(inv);
    }

    @Override
    public boolean onCommand(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String label,
            @NotNull String[] args
    ) {
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        if ("tudysell".equals(cmd)) {
            if (!sender.hasPermission("tudysell.admin")) {
                send(sender, "no-permission");
                return true;
            }
            if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
                reloadConfig();
                reloadMessages();
                send(sender, "reloaded");
                return true;
            }
            sender.sendMessage(MM.deserialize("<gray>Kullanım: <white>/tudysell reload</white></gray>"));
            return true;
        }

        if (!(sender instanceof Player player)) {
            send(sender, "only-players");
            return true;
        }

        if ("hepsinisat".equals(cmd)) {
            openSellAllConfirmDialog(player);
            return true;
        }

        if ("satisgecmisi".equals(cmd)) {
            if (args.length >= 1 && !args[0].equalsIgnoreCase(player.getName())) {
                if (!player.hasPermission("tudysell.admin")) {
                    send(player, "no-permission");
                    return true;
                }
                String targetName = args[0];
                storageProvider.loadHistoryByName(targetName, 180).thenAccept(list ->
                        player.getScheduler().run(this, t -> openHistoryGui(player, targetName, list, 0), null)
                );
                return true;
            }
            storageProvider.loadHistoryByUuid(player.getUniqueId(), 180).thenAccept(list ->
                    player.getScheduler().run(this, t -> openHistoryGui(player, player.getName(), list, 0), null)
            );
            return true;
        }

        openSellGui(player);
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(
            @NotNull CommandSender sender,
            @NotNull Command command,
            @NotNull String label,
            @NotNull String[] args
    ) {
        String cmd = command.getName().toLowerCase(Locale.ROOT);
        if ("tudysell".equals(cmd) && args.length == 1 && sender.hasPermission("tudysell.admin")) {
            return "reload".startsWith(args[0].toLowerCase(Locale.ROOT)) ? List.of("reload") : List.of();
        }
        if ("satisgecmisi".equals(cmd) && args.length == 1 && sender.hasPermission("tudysell.admin")) {
            String lower = args[0].toLowerCase(Locale.ROOT);
            List<String> out = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(lower)) out.add(p.getName());
            }
            return out;
        }
        return List.of();
    }

    private ItemStack createUiItem(Material mat, String name, List<String> loreRaw) {
        ItemStack stack = new ItemStack(mat);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(name.isEmpty() ? Component.empty() : MM.deserialize(name).decoration(TextDecoration.ITALIC, false));
            if (!loreRaw.isEmpty()) {
                List<Component> lore = new ArrayList<>();
                for (String line : loreRaw) lore.add(line.isEmpty() ? Component.empty() : MM.deserialize(line).decoration(TextDecoration.ITALIC, false));
                meta.lore(lore);
            }
            meta.addItemFlags(ItemFlag.values());
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private String formatMaterialName(Material mat) {
        String[] parts = mat.name().toLowerCase(Locale.ROOT).split("_");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) sb.append(' ');
            if (!parts[i].isEmpty()) sb.append(Character.toUpperCase(parts[i].charAt(0))).append(parts[i].substring(1));
        }
        return sb.toString();
    }

    private void send(CommandSender sender, String key, TagResolver... resolvers) {
        String base = "messages." + key;
        String type = messagesConfig.getString(base + ".type", "CHAT").trim().toUpperCase(Locale.ROOT);
        String textRaw = messagesConfig.getString(base + ".text", "");
        if (textRaw == null || textRaw.isBlank()) return;
        Component comp = MM.deserialize(textRaw, resolvers);
        if (!(sender instanceof Player player)) {
            sender.sendMessage(comp);
            return;
        }
        switch (type) {
            case "ACTIONBAR" -> player.sendActionBar(comp);
            case "TITLE" -> {
                String sub = messagesConfig.getString(base + ".subtitle", "");
                player.showTitle(Title.title(comp, MM.deserialize(sub != null ? sub : "", resolvers),
                        Title.Times.times(Duration.ofMillis(200), Duration.ofMillis(1800), Duration.ofMillis(300))));
            }
            default -> player.sendMessage(comp);
        }
    }

    private String formatShort(double amount) {
        if (amount >= 1_000_000_000_000.0) return FMT.format(amount / 1_000_000_000_000.0) + "T";
        if (amount >= 1_000_000_000.0) return FMT.format(amount / 1_000_000_000.0) + "B";
        if (amount >= 1_000_000.0) return FMT.format(amount / 1_000_000.0) + "M";
        if (amount >= 1_000.0) return FMT.format(amount / 1_000.0) + "K";
        return FMT.format(amount);
    }
}
