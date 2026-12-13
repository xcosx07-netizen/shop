package me.alzubairking.pinkshop;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.milkbowl.vault.economy.Economy;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.RegisteredServiceProvider;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class PinkShop extends JavaPlugin implements Listener {
    private static final TextColor PINK = TextColor.color(0xFF69B4);

    private static class Menu implements InventoryHolder {
        final Map<Integer, Runnable> buttons = new HashMap<>();
        Inventory inv;
        public Inventory getInventory() { return inv; }
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (sender instanceof Player p) openMain(p);
        return true;
    }

    private Menu menu(String title) {
        Menu m = new Menu();
        m.inv = getServer().createInventory(m, 27, Component.text(title, PINK, TextDecoration.BOLD));
        ItemStack pane = item(Material.PINK_STAINED_GLASS_PANE, " ");
        for (int i = 0; i < 27; i++) m.inv.setItem(i, pane);
        return m;
    }

    private ItemStack item(Material type, String name, String... lore) {
        ItemStack stack = new ItemStack(type);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Component.text(name, PINK).decoration(TextDecoration.ITALIC, false));
        meta.lore(java.util.Arrays.stream(lore)
                .map(l -> (Component) Component.text(l, NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false))
                .toList());
        stack.setItemMeta(meta);
        return stack;
    }

    private void button(Menu m, int slot, ItemStack icon, Runnable action) {
        m.inv.setItem(slot, icon);
        m.buttons.put(slot, action);
    }

    private void openMain(Player p) {
        Menu m = menu("SHOP");
        ConfigurationSection cats = getConfig().getConfigurationSection("categories");
        int slot = 10;
        for (String name : cats.getKeys(false)) {
            if (slot > 16) break;
            Material icon = Material.matchMaterial(cats.getString(name + ".icon", "CHEST"));
            button(m, slot, item(icon == null ? Material.CHEST : icon, name), () -> openCategory(p, name));
            slot += 2;
        }
        p.openInventory(m.inv);
    }

    private void openCategory(Player p, String name) {
        Menu m = menu("SHOP - " + name);
        ConfigurationSection items = getConfig().getConfigurationSection("categories." + name + ".items");
        int slot = 9;
        for (String key : items.getKeys(false)) {
            if (slot > 17) break;
            Material type = Material.matchMaterial(key);
            if (type == null) continue;
            double price = items.getDouble(key);
            button(m, slot++, item(type, pretty(type), "Price: $" + price), () -> openBuy(p, name, type, price, 1));
        }
        button(m, 22, item(Material.ARROW, "Back"), () -> openMain(p));
        p.openInventory(m.inv);
    }

    private void openBuy(Player p, String category, Material type, double price, int amount) {
        Menu m = menu("BUY " + pretty(type));
        int max = type.getMaxStackSize();
        ItemStack shown = item(type, pretty(type), "Amount: " + amount, "Total: $" + price * amount);
        shown.setAmount(amount);
        m.inv.setItem(13, shown);
        int[][] steps = {{10, -10}, {11, -1}, {15, 1}, {16, 10}};
        for (int[] s : steps) {
            int next = Math.max(1, Math.min(max, amount + s[1]));
            Material color = s[1] < 0 ? Material.RED_DYE : Material.LIME_DYE;
            button(m, s[0], item(color, (s[1] > 0 ? "+" : "") + s[1]), () -> openBuy(p, category, type, price, next));
        }
        button(m, 21, item(Material.BARRIER, "Cancel"), () -> openCategory(p, category));
        button(m, 23, item(Material.PINK_CONCRETE, "Confirm"), () -> buy(p, type, price, amount));
        p.openInventory(m.inv);
    }

    private void buy(Player p, Material type, double price, int amount) {
        RegisteredServiceProvider<Economy> rsp = getServer().getServicesManager().getRegistration(Economy.class);
        if (rsp == null) {
            p.sendMessage(Component.text("No economy plugin found.", NamedTextColor.RED));
            return;
        }
        if (p.getInventory().firstEmpty() == -1) {
            p.sendMessage(Component.text("Your inventory is full.", NamedTextColor.RED));
            return;
        }
        double total = price * amount;
        Economy eco = rsp.getProvider();
        if (!eco.has(p, total) || !eco.withdrawPlayer(p, total).transactionSuccess()) {
            p.sendMessage(Component.text("Not enough money.", NamedTextColor.RED));
            return;
        }
        p.getInventory().addItem(new ItemStack(type, amount));
        p.sendMessage(Component.text("Bought " + amount + " " + pretty(type) + " for $" + total, PINK));
    }

    private String pretty(Material type) {
        return type.name().toLowerCase().replace('_', ' ');
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu m)) return;
        e.setCancelled(true);
        Runnable action = m.buttons.get(e.getRawSlot());
        // run next tick: opening inventories inside a click event is unsafe
        if (action != null) getServer().getScheduler().runTask(this, action);
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof Menu) e.setCancelled(true);
    }
}
