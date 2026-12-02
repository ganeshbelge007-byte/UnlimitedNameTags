package com.kingdomog.unlimitednametags;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import java.util.HashMap;
import java.util.Map;

final class TagGuiHolder implements InventoryHolder {
    private Inventory inventory;
    final Map<Integer, String> tagsBySlot = new HashMap<>();
    void setInventory(Inventory inventory) { this.inventory = inventory; }
    @Override public Inventory getInventory() { return inventory; }
}
