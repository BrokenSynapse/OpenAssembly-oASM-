package dev.industrialoc;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Items;
import net.minecraft.item.*;
import net.minecraft.nbt.*;
import net.minecraft.util.*;
import net.minecraft.util.text.*;
import net.minecraft.world.World;

final class AssemblyEeprom extends Item {
    private static final byte[] FACTORY = BootAssembly.assemble(BootAssembly.FACTORY);
    static byte[] image(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag != null && tag.hasKey("IndustrialBootROM") ? tag.getByteArray("IndustrialBootROM") : FACTORY;
    }

    static int flash(ItemStack chip, String source) {
        byte[] bytes = BootAssembly.assemble(source);
        chip.setTagInfo("IndustrialBootROM", new NBTTagByteArray(bytes));
        return bytes.length;
    }
    @Override public ActionResult<ItemStack> onItemRightClick(World world, EntityPlayer player, EnumHand hand) {
        ItemStack chip = player.getHeldItem(hand);
        ItemStack book = player.getHeldItemOffhand();
        if (hand != EnumHand.MAIN_HAND || !player.isSneaking()
                || (book.getItem() != Items.WRITABLE_BOOK && book.getItem() != Items.WRITTEN_BOOK))
            return new ActionResult<>(EnumActionResult.PASS, chip);
        if (!world.isRemote) {
            try {
                NBTTagCompound tag = book.getTagCompound();
                if (tag == null) throw new IllegalArgumentException("Book has no program");
                NBTTagList pages = tag.getTagList("pages", 8);
                StringBuilder source = new StringBuilder();
                for (int i = 0; i < pages.tagCount(); i++) {
                    String page = pages.getStringTagAt(i);
                    if (book.getItem() == Items.WRITTEN_BOOK) {
                        ITextComponent component = ITextComponent.Serializer.jsonToComponent(page);
                        if (component == null) throw new IllegalArgumentException("Invalid book page");
                        page = component.getUnformattedText();
                    }
                    source.append(page).append('\n');
                    if (source.length() > 32768) throw new IllegalArgumentException("Assembly source too long");
                }
                int count = flash(chip, source.toString());

                player.sendMessage(new TextComponentString("Flashed " + count + " bytes to Assembly EEPROM."));
            } catch (RuntimeException e) {
                player.sendMessage(new TextComponentString("Flash failed: " + e.getMessage()));
                return new ActionResult<>(EnumActionResult.FAIL, chip);
            }
        }
        return new ActionResult<>(EnumActionResult.SUCCESS, chip);
    }
}
