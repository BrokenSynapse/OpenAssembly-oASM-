package dev.industrialoc;

import net.minecraft.nbt.ByteArrayTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.network.chat.Component.Serializer;

final class AssemblyEeprom extends PartItem {
   private static final byte[] FACTORY = BootAssembly.assemble("BOOT DISK");

   static byte[] image(ItemStack stack) {
      CompoundTag tag = stack.getTag();
      return tag != null && tag.contains("IndustrialBootROM") ? tag.getByteArray("IndustrialBootROM") : FACTORY;
   }

   static int flash(ItemStack chip, String source) {
      byte[] bytes = BootAssembly.assemble(source);
      chip.addTagElement("IndustrialBootROM", new ByteArrayTag(bytes));
      return bytes.length;
   }

   @Override public InteractionResultHolder<ItemStack> use(Level world, Player player, InteractionHand hand) {
      ItemStack chip = player.getItemInHand(hand);
      ItemStack book = player.getOffhandItem();
      if (hand == InteractionHand.MAIN_HAND
         && player.isShiftKeyDown()
         && (book.getItem() == Items.WRITABLE_BOOK || book.getItem() == Items.WRITTEN_BOOK)) {
         if (!world.isClientSide) {
            try {
               CompoundTag tag = book.getTag();
               if (tag == null) {
                  throw new IllegalArgumentException("Book has no program");
               }

               ListTag pages = tag.getList("pages", 8);
               StringBuilder source = new StringBuilder();

               for (int i = 0; i < pages.size(); i++) {
                  String page = pages.getString(i);
                  if (book.getItem() == Items.WRITTEN_BOOK) {
                     Component component = Serializer.fromJson(page);
                     if (component == null) {
                        throw new IllegalArgumentException("Invalid book page");
                     }

                     page = component.getString();
                  }

                  source.append(page).append('\n');
                  if (source.length() > 32768) {
                     throw new IllegalArgumentException("Assembly source too long");
                  }
               }

               int count = flash(chip, source.toString());
               player.sendSystemMessage(Component.literal("Flashed " + count + " bytes to Assembly EEPROM."));
            } catch (RuntimeException var12) {
               player.sendSystemMessage(Component.literal("Flash failed: " + var12.getMessage()));
               return new InteractionResultHolder(InteractionResult.FAIL, chip);
            }
         }

         return new InteractionResultHolder(InteractionResult.SUCCESS, chip);
      } else {
         return new InteractionResultHolder(InteractionResult.PASS, chip);
      }
   }
}
