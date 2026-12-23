package mochilas;

import java.util.UUID;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Tag;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

public final class Mochilas extends JavaPlugin implements Listener {
    private NamespacedKey idKey, dataKey, recipeKey;

    private static final class Menu implements InventoryHolder {
        final int slot;
        final String id;
        Inventory inv;
        Menu(int slot, String id) { this.slot = slot; this.id = id; }
        @Override public Inventory getInventory() { return inv; }
    }

    @Override
    public void onEnable() {
        idKey = new NamespacedKey(this, "id");
        dataKey = new NamespacedKey(this, "contenido");
        recipeKey = new NamespacedKey(this, "mochila");

        ShapedRecipe recipe = new ShapedRecipe(recipeKey, crearMochila());
        recipe.shape("LLL", "LCL", "LLL");
        recipe.setIngredient('L', Material.LEATHER);
        recipe.setIngredient('C', Material.CHEST);
        getServer().addRecipe(recipe);
        getServer().getPluginManager().registerEvents(this, this);
    }

    @Override
    public void onDisable() {
        for (Player p : getServer().getOnlinePlayers()) {
            if (p.getOpenInventory().getTopInventory().getHolder() instanceof Menu m) {
                guardar(p, m);
                p.closeInventory();
            }
        }
    }

    private ItemStack crearMochila() {
        ItemStack item = new ItemStack(Material.KNOWLEDGE_BOOK);
        ItemMeta meta = item.getItemMeta();
        meta.itemName(Component.text("Mochila"));
        meta.setItemModel(NamespacedKey.minecraft("brown_bundle"));
        meta.setMaxStackSize(1);
        meta.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, "nueva");
        item.setItemMeta(meta);
        return item;
    }

    private String idDe(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(idKey, PersistentDataType.STRING);
    }

    @EventHandler
    public void alEntrar(PlayerJoinEvent e) {
        e.getPlayer().discoverRecipe(recipeKey);
    }

    @EventHandler
    public void alUsar(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        ItemStack item = e.getItem();
        String id = idDe(item);
        if (id == null) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        int slot = e.getHand() == EquipmentSlot.OFF_HAND ? 40 : p.getInventory().getHeldItemSlot();

        ItemMeta meta = item.getItemMeta();
        if (id.equals("nueva")) {
            id = UUID.randomUUID().toString();
            meta.getPersistentDataContainer().set(idKey, PersistentDataType.STRING, id);
            item.setItemMeta(meta);
            p.getInventory().setItem(slot, item);
        }

        Menu menu = new Menu(slot, id);
        menu.inv = getServer().createInventory(menu, 27, Component.text("Mochila"));
        byte[] data = meta.getPersistentDataContainer().get(dataKey, PersistentDataType.BYTE_ARRAY);
        if (data != null) menu.inv.setContents(ItemStack.deserializeItemsFromBytes(data));
        p.openInventory(menu.inv);
    }

    private void guardar(Player p, Menu m) {
        ItemStack item = p.getInventory().getItem(m.slot);
        if (!m.id.equals(idDe(item))) return;
        ItemMeta meta = item.getItemMeta();
        meta.getPersistentDataContainer().set(dataKey, PersistentDataType.BYTE_ARRAY,
                ItemStack.serializeItemsAsBytes(m.inv.getContents()));
        item.setItemMeta(meta);
        p.getInventory().setItem(m.slot, item);
    }

    // No se permiten mochilas, shulkers ni sacos dentro, ni mover la mochila abierta
    private boolean prohibido(ItemStack i) {
        if (i == null || i.getType().isAir()) return false;
        return idDe(i) != null || Tag.SHULKER_BOXES.isTagged(i.getType())
                || i.getType().name().endsWith("BUNDLE");
    }

    @EventHandler
    public void alClic(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu m)) return;
        Player p = (Player) e.getWhoClicked();
        ItemStack cambio = null;
        if (e.getHotbarButton() >= 0) cambio = p.getInventory().getItem(e.getHotbarButton());
        if (e.getClick() == ClickType.SWAP_OFFHAND) cambio = p.getInventory().getItemInOffHand();
        if (prohibido(e.getCurrentItem()) || prohibido(e.getCursor()) || prohibido(cambio)) {
            e.setCancelled(true);
            return;
        }
        getServer().getScheduler().runTask(this, () -> {
            if (p.getOpenInventory().getTopInventory() == m.inv) guardar(p, m);
        });
    }

    @EventHandler
    public void alArrastrar(InventoryDragEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof Menu m)) return;
        Player p = (Player) e.getWhoClicked();
        if (prohibido(e.getOldCursor())) {
            e.setCancelled(true);
            return;
        }
        getServer().getScheduler().runTask(this, () -> {
            if (p.getOpenInventory().getTopInventory() == m.inv) guardar(p, m);
        });
    }

    @EventHandler
    public void alCerrar(InventoryCloseEvent e) {
        if (e.getInventory().getHolder() instanceof Menu m) guardar((Player) e.getPlayer(), m);
    }
}
