package com.danil.gregmod;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;

public class GregMenu extends AbstractContainerMenu {

    public static final int EQUIP_SLOTS = 6;    // 0: шлем, 1: нагрудник, 2: поножи, 3: ботинки, 4: осн. рука, 5: лев. рука
    public static final int BACKPACK_SLOTS = 27;
    public static final int GREG_TOTAL_SLOTS = EQUIP_SLOTS + BACKPACK_SLOTS;

    private static final EquipmentSlot[] ARMOR_ORDER = {
            EquipmentSlot.HEAD,
            EquipmentSlot.CHEST,
            EquipmentSlot.LEGS,
            EquipmentSlot.FEET
    };

    private final Container equipment;
    private final Container backpack;

    // Конструктор для клиента
    public GregMenu(int syncId, Inventory playerInv) {
        this(syncId, playerInv, new SimpleContainer(EQUIP_SLOTS), new SimpleContainer(BACKPACK_SLOTS));
    }

    // Конструктор для сервера
    public GregMenu(int syncId, Inventory playerInv, Container equipment, Container backpack) {
        super(GregMod.GREG_MENU, syncId);
        this.equipment = equipment;
        this.backpack = backpack;

        checkContainerSize(equipment, EQUIP_SLOTS);
        checkContainerSize(backpack, BACKPACK_SLOTS);
        equipment.startOpen(playerInv.player);
        backpack.startOpen(playerInv.player);

        // 0..3: 4 слота брони (в верхнем ряду слева)
        for (int i = 0; i < 4; i++) {
            final EquipmentSlot expected = ARMOR_ORDER[i];
            this.addSlot(new Slot(equipment, i, 8 + i * 18, 20) {
                @Override
                public int getMaxStackSize() {
                    return 1;
                }

                @Override
                public boolean mayPlace(ItemStack stack) {
                    return stack.getItem() instanceof ArmorItem armor && armor.getEquipmentSlot() == expected;
                }
            });
        }

        // 4: основная рука (меч, кирка, топор)
        this.addSlot(new Slot(equipment, 4, 116, 20));

        // 5: левая рука (щит, факелы и т.д.)
        this.addSlot(new Slot(equipment, 5, 134, 20));

        // 6..32: 27 слотов рюкзака (3x9)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(backpack, col + row * 9, 8 + col * 18, 50 + row * 18));
            }
        }

        // 33..59: основной инвентарь игрока (3x9)
        int playerInvY = 118;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInv, col + row * 9 + 9, 8 + col * 18, playerInvY + row * 18));
            }
        }

        // 60..68: хотбар игрока (1x9)
        int hotbarY = playerInvY + 58;
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInv, col, 8 + col * 18, hotbarY));
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack copy = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            copy = stack.copy();

            if (index < GREG_TOTAL_SLOTS) {
                // Из Грега -> игроку
                if (!this.moveItemStackTo(stack, GREG_TOTAL_SLOTS, this.slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else {
                // Из игрока -> сначала пытаемся надеть броню в нужный слот
                if (stack.getItem() instanceof ArmorItem armor) {
                    int armorSlotIndex = getArmorSlotIndex(armor.getEquipmentSlot());
                    if (armorSlotIndex >= 0 && !this.slots.get(armorSlotIndex).hasItem()) {
                        if (this.moveItemStackTo(stack, armorSlotIndex, armorSlotIndex + 1, false)) {
                            slot.setChanged();
                            return copy;
                        }
                    }
                }
                // Иначе кладём в рюкзак Грега (слоты 6..32)
                if (!this.moveItemStackTo(stack, EQUIP_SLOTS, GREG_TOTAL_SLOTS, false)) {
                    return ItemStack.EMPTY;
                }
            }

            if (stack.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
        }
        return copy;
    }

    private int getArmorSlotIndex(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> 0;
            case CHEST -> 1;
            case LEGS -> 2;
            case FEET -> 3;
            default -> -1;
        };
    }

    @Override
    public boolean stillValid(Player player) {
        return this.equipment.stillValid(player) && this.backpack.stillValid(player);
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        this.equipment.stopOpen(player);
        this.backpack.stopOpen(player);
    }
}