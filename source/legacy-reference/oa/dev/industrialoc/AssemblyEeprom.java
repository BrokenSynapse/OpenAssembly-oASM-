package dev.industrialoc;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagByteArray;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.util.ActionResult;
import net.minecraft.util.EnumActionResult;
import net.minecraft.util.EnumHand;
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.util.text.ITextComponent.Serializer;
import net.minecraft.world.World;

final class AssemblyEeprom extends Item {
   private static final byte[] FACTORY = BootAssembly.assemble("BOOT DISK");

   static byte[] image(ItemStack stack) {
      NBTTagCompound tag = stack.func_77978_p();
      return tag != null && tag.func_74764_b("IndustrialBootROM") ? tag.func_74770_j("IndustrialBootROM") : FACTORY;
   }

   static int flash(ItemStack chip, String source) {
      byte[] bytes = BootAssembly.assemble(source);
      chip.func_77983_a("IndustrialBootROM", new NBTTagByteArray(bytes));
      return bytes.length;
   }

   public ActionResult<ItemStack> func_77659_a(World world, EntityPlayer player, EnumHand hand) {
      ItemStack chip = player.func_184586_b(hand);
      ItemStack book = player.func_184592_cb();
      if (hand == EnumHand.MAIN_HAND
         && player.func_70093_af()
         && (book.func_77973_b() == Items.field_151099_bA || book.func_77973_b() == Items.field_151164_bB)) {
         if (!world.field_72995_K) {
            try {
               NBTTagCompound tag = book.func_77978_p();
               if (tag == null) {
                  throw new IllegalArgumentException("Book has no program");
               }

               NBTTagList pages = tag.func_150295_c("pages", 8);
               StringBuilder source = new StringBuilder();

               for (int i = 0; i < pages.func_74745_c(); i++) {
                  String page = pages.func_150307_f(i);
                  if (book.func_77973_b() == Items.field_151164_bB) {
                     ITextComponent component = Serializer.func_150699_a(page);
                     if (component == null) {
                        throw new IllegalArgumentException("Invalid book page");
                     }

                     page = component.func_150260_c();
                  }

                  source.append(page).append('\n');
                  if (source.length() > 32768) {
                     throw new IllegalArgumentException("Assembly source too long");
                  }
               }

               int count = flash(chip, source.toString());
               player.func_145747_a(new TextComponentString("Flashed " + count + " bytes to Assembly EEPROM."));
            } catch (RuntimeException var12) {
               player.func_145747_a(new TextComponentString("Flash failed: " + var12.getMessage()));
               return new ActionResult(EnumActionResult.FAIL, chip);
            }
         }

         return new ActionResult(EnumActionResult.SUCCESS, chip);
      } else {
         return new ActionResult(EnumActionResult.PASS, chip);
      }
   }
}
