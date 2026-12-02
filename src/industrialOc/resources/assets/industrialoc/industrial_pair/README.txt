OpenAssembly Companion

Boot the standard OpenOS installation floppy in VM A. Connect two blank hard drives and this companion floppy, then run install-pair.lua with both destination addresses. It copies the same OpenOS files to both drives and adds the scheduler client and worker command.

Each VM can have its own boot address, even if both use the same EEPROM program. Power on the case to start the primary OpenOS console and the headless worker together. Put task scripts on VM B under /usr/industrial-jobs. On VM A, use require("industrial_scheduler").submit("task", args) and .poll().

Shared component calls use stock OpenComputers scheduling. Give jobs exclusive ownership of devices if simultaneous commands would conflict.
