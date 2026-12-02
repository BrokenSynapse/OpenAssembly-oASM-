#include <Python.h>
#include "../guest/peripheral.h"
#include "../guest/fetch_view.h"

static PyObject *exchange(PyObject *self, PyObject *packet) {
    char *data;
    Py_ssize_t size;
    if (PyBytes_AsStringAndSize(packet, &data, &size) < 0) return NULL;
    if (size < 1 || size > 32768)
        return PyErr_Format(PyExc_ValueError, "invalid device 12 packet size");
    uint32_t length = ioc_peripheral_submit((unsigned char *)data, size);
    if (!length) return PyErr_Format(PyExc_OSError, "device 12 rejected packet");
    PyObject *reply = PyBytes_FromStringAndSize(NULL, length);
    if (reply) ioc_peripheral_read((unsigned char *)PyBytes_AS_STRING(reply), length);
    return reply;
}

static PyObject *show_fetch(PyObject *self,PyObject *args){
    extern unsigned ioc_fetch_row(void);
    const char *art;
    PyObject *colors;
    unsigned palette[10];
    if(!PyArg_ParseTuple(args,"sO!",&art,&PyTuple_Type,&colors))return NULL;
    if(PyTuple_GET_SIZE(colors)!=10)return PyErr_Format(PyExc_ValueError,"Expected ten ASCII shades");
    for(int i=0;i<10;i++){
        palette[i]=PyLong_AsUnsignedLong(PyTuple_GET_ITEM(colors,i));
        if(PyErr_Occurred())return NULL;
    }
    return PyBool_FromLong(ioc_fetch_inline(art,ioc_fetch_row(),palette));
}
static PyObject *hardware_report(PyObject *self,PyObject *unused){
    char cpu[96],gpu[96];
    ioc_hardware_report(22,cpu,sizeof(cpu));
    ioc_hardware_report(23,gpu,sizeof(gpu));
    return Py_BuildValue("(ss)",cpu,gpu);
}
static PyObject *graphics(PyObject *self, PyObject *args) {
    unsigned op, a=0, b=0;
    if (!PyArg_ParseTuple(args,"I|II",&op,&a,&b)) return NULL;
    return PyLong_FromUnsignedLong(ioc_request(13,op,a,b));
}
static PyObject *task_op(PyObject *self,PyObject *args){
    unsigned op,arg=0,lane=0;
    if(!PyArg_ParseTuple(args,"I|II",&op,&arg,&lane))return NULL;
    if(op<44||op>47)return PyErr_Format(PyExc_ValueError,"Invalid task operation");
    return PyLong_FromLong((int32_t)ioc_request(8,op,arg,lane));
}
static PyObject *system_info(PyObject *self,PyObject *unused){
    return Py_BuildValue("(IIK)",ioc_cpu_count(),ioc_read(8),(unsigned long long)ioc_powered_ticks());
}
static PyObject *ink(PyObject *self,PyObject *arg){
    unsigned long rgb=PyLong_AsUnsignedLong(arg);
    if(PyErr_Occurred())return NULL;
    ioc_request(8,14,rgb&0xffffff,0);Py_RETURN_NONE;
}
static PyObject *terminal(PyObject *self, PyObject *unused) {
    return PyLong_FromUnsignedLong(ioc_request(8,18,1,0));
}
static PyObject *epoch_barrier(PyObject *self, PyObject *unused) {
    ioc_request(8,20,0,0);
    Py_RETURN_NONE;
}
extern const char *ioc_addfile(const char*,const unsigned char*,unsigned);
extern void ioc_prompt(const char*,unsigned);
extern unsigned ioc_edit_width(void),ioc_key(void);
extern void ioc_draw(const char*,const unsigned*,unsigned,unsigned,int);
extern int ioc_runfile_args(const char *,unsigned,const char *const *);
static PyObject *runfile(PyObject *self,PyObject *args){
    Py_ssize_t n=PyTuple_GET_SIZE(args);
    if(n<1 || n>129)return PyErr_Format(PyExc_TypeError,"Expected a WASM path and up to 128 arguments");
    const char *argv[129];
    for(Py_ssize_t i=0;i<n;i++){
        Py_ssize_t size;
        argv[i]=PyUnicode_AsUTF8AndSize(PyTuple_GET_ITEM(args,i),&size);
        if(!argv[i])return NULL;
        if(memchr(argv[i],0,size))return PyErr_Format(PyExc_ValueError,"Program argument contains NUL");
    }
    int status=ioc_runfile_args(argv[0],(unsigned)(n-1),argv+1);
    if(status==-2)return PyErr_Format(PyExc_ValueError,"WASM arguments exceed 4096 bytes");
    return PyLong_FromLong(status);
}
extern const char *ioc_movefile(const char *,const char *);
static PyObject *movefile(PyObject *self,PyObject *args){
    const char *src,*dst=NULL;
    if(!PyArg_ParseTuple(args,"s|z",&src,&dst))return NULL;
    const char *err=ioc_movefile(src,dst);
    if(err)return PyErr_Format(PyExc_OSError,"%s",err);
    Py_RETURN_NONE;
}
static PyObject *addfile(PyObject *self,PyObject *args){
    const char *name,*data;Py_ssize_t size;
    if(!PyArg_ParseTuple(args,"sy#",&name,&data,&size))return NULL;
    const char *error=ioc_addfile(name,(const unsigned char*)data,size);
    if(error)return PyErr_Format(PyExc_OSError,"%s",error);
    Py_RETURN_NONE;
}
static PyObject *optical(PyObject *self,PyObject *args){
    unsigned at;unsigned char data[1024];
    if(!PyArg_ParseTuple(args,"I",&at))return NULL;
    unsigned n=ioc_request(11,15,at,(uintptr_t)data);
    return PyBytes_FromStringAndSize((char*)data,n<=1024?n:0);
}
static PyObject *prompt(PyObject *self,PyObject *args){
    const char *s;unsigned color;
    if(!PyArg_ParseTuple(args,"sI",&s,&color))return NULL;
    ioc_prompt(s,color);return PyLong_FromUnsignedLong(ioc_edit_width());
}
static PyObject *poll_key(PyObject *self,PyObject *unused){
    unsigned code=ioc_request(8,17,0,0);
    if(code&0x40000000u)code=code&0x20000000u?0:code&65535u;
    else if(code>65536u)code=ioc_request(8,2,0,0);
    return PyLong_FromUnsignedLong(code);
}
static PyObject *key(PyObject *self,PyObject *unused){return PyLong_FromUnsignedLong(ioc_key());}
static PyObject *draw(PyObject *self,PyObject *args){
    const char *s;Py_ssize_t n;PyObject *list;unsigned cursor;int finish;unsigned colors[80];
    if(!PyArg_ParseTuple(args,"s#O!Ip",&s,&n,&PyList_Type,&list,&cursor,&finish))return NULL;
    if(n>ioc_edit_width() || PyList_Size(list)!=n || cursor>=ioc_edit_width())
        return PyErr_Format(PyExc_ValueError,"Invalid terminal row");
    for(int i=0;i<n;i++){colors[i]=PyLong_AsUnsignedLong(PyList_GET_ITEM(list,i));if(PyErr_Occurred())return NULL;}
    ioc_draw(s,colors,n,cursor,finish);Py_RETURN_NONE;
}
extern int ioc_disk_usage(const char *path,unsigned *bytes);
static PyObject *disk_usage(PyObject *self,PyObject *arg){
    const char *path=PyUnicode_AsUTF8(arg);
    if(!path)return NULL;
    unsigned bytes;
    if(!ioc_disk_usage(path,&bytes))return PyErr_Format(PyExc_OSError,"Path unavailable: %s",path);
    return PyLong_FromUnsignedLong(bytes);
}
extern void ioc_banner(const char *,const char *);
static PyObject *boot_banner(PyObject *self,PyObject *unused){
    ioc_banner("Burmese | Python " PY_VERSION,"Type python to open the interactive Python prompt.");
    Py_RETURN_NONE;
}
static PyObject *disk_capacity(PyObject *self,PyObject *unused){
    return PyLong_FromUnsignedLong(ioc_request(9,0,0,0));
}
static PyMethodDef methods[] = {
    {"boot_banner",boot_banner,METH_NOARGS,"Draw the Burmese boot greeting."},
    {"disk_capacity",disk_capacity,METH_NOARGS,"Boot drive capacity in bytes."},
    {"disk_usage",disk_usage,METH_O,"Sum visible file sizes under an absolute path."},
    {"system_info",system_info,METH_NOARGS,"Logical CPUs, installed RAM bytes and powered ticks."},
    {"ink",ink,METH_O,"Set terminal foreground RGB."},
    {"task_op",task_op,METH_VARARGS,"Native task control and result collection."},
    {"run_wasm",runfile,METH_VARARGS,"Run a foreground oASM program and return its exit status."},
    {"move_file",movefile,METH_VARARGS,"Rename or unlink one disk file."},
    {"install_file",addfile,METH_VARARGS,"Install a new ustar file."},
    {"optical_read",optical,METH_VARARGS,"Read an optical block at a byte offset."},
    {"edit_prompt",prompt,METH_VARARGS,"Begin editing a terminal row."},
    {"edit_draw",draw,METH_VARARGS,"Paint styled terminal cells."},
    {"poll_key",poll_key,METH_NOARGS,"Poll one terminal key without waiting."},
    {"edit_key",key,METH_NOARGS,"Read a terminal key."},
    {"epoch_barrier", epoch_barrier, METH_NOARGS, "Yield to the next peripheral epoch."},
    {"show_fetch", show_fetch, METH_VARARGS, "Attach high-resolution ASCII artwork to the terminal output."},
    {"hardware_report", hardware_report, METH_NOARGS, "CPU and GPU identification strings."},
    {"graphics", graphics, METH_VARARGS, "Submit a native oASM graphics operation."},
    {"restore_terminal", terminal, METH_NOARGS, "Restore the cell terminal on the T4."},
    {"exchange", exchange, METH_O, "Submit one device 12 request and read its reply."},
    {NULL, NULL, 0, NULL}
};

static struct PyModuleDef module = {PyModuleDef_HEAD_INIT, "_ioc", NULL, -1, methods};

PyMODINIT_FUNC PyInit__ioc(void) {
    return PyModule_Create(&module);
}

int industrial_main(void) {
    if (PyImport_AppendInittab("_ioc", PyInit__ioc) < 0) return 1;
    PyConfig config;
    PyConfig_InitIsolatedConfig(&config);
    config.buffered_stdio = 0;
    config.write_bytecode = 0;
    config.site_import = 0; /* The guest has no site-packages tree at boot. */
    /* Provisioned once per disk, retained across reload. */
    FILE *seed = fopen("/boot/hashseed", "rb");
    uint32_t key;
    if (!seed) return 2;
    int seeded = fread(&key, sizeof(key), 1, seed) == 1;
    fclose(seed);
    if (!seeded) return 2;
    config.use_hash_seed = 1;
    config.hash_seed = key;
    PyStatus s = PyConfig_SetString(&config, &config.home, L"/");
    if (!PyStatus_Exception(s)) s = PyConfig_SetString(&config, &config.run_filename, L"/boot/init.py");
    if (!PyStatus_Exception(s)) s = Py_InitializeFromConfig(&config);
    PyConfig_Clear(&config);
    if (PyStatus_Exception(s)) {
        fprintf(stderr, "Python startup: %s\n", s.err_msg ? s.err_msg : "failed");
        return 1;
    }
    return Py_RunMain();
}

