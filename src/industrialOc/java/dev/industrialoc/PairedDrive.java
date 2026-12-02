package dev.industrialoc;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

/** Both media have independent slots. The OC disk component keeps its native inventory and filesystem. */
public final class PairedDrive extends OcFloppyTray implements RecordDeck.Port {
    final DiscMenu.Tray floppy=new DiscMenu.Tray(){
        public ItemStack medium(){return PairedDrive.super.medium();}
        public void medium(ItemStack s){PairedDrive.super.medium(s);}
        public boolean acceptsMedium(ItemStack s){return PairedDrive.super.acceptsMedium(s);}
    };
    private ItemStack optical=ItemStack.EMPTY;
    private final RecordDeck deck=new RecordDeck();
    public RecordDeck deck(){return deck;}
    public void setDoorOpen(boolean value){open=value;markDirty();}
    private boolean open;
    public boolean doorOpen(){return open;}
    public ItemStack medium(){return optical;}
    public void medium(ItemStack s){deck.reset();open=false;optical=s;deck.sync(this);}
    public boolean acceptsMedium(ItemStack s){return IndustrialOC.isDisc(s.getItem())||s.getItem() instanceof net.minecraft.item.ItemRecord;}
    void restoreOptical(NBTTagCompound n){open=n.getBoolean("TrayOpen");optical=new ItemStack(n.getCompoundTag("Disc"));deck.load(n.getCompoundTag("Audio"));}
    public void writeToNBTForServer(NBTTagCompound n){super.writeToNBTForServer(n);n.setBoolean("TrayOpen",open);n.setTag("Disc",optical.serializeNBT());n.setTag("Audio",deck.save());}
    public void readFromNBTForServer(NBTTagCompound n){super.readFromNBTForServer(n);restoreOptical(n);}
}
