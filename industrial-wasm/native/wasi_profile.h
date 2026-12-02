/* WASI guest profile: empty environment, tick clock, no host descriptors. */
static m3ApiRawFunction(wasi_denied) {
    m3ApiReturnType(uint32_t)
    m3ApiReturn(76);
}
static m3ApiRawFunction(wasi_empty) {
    m3ApiReturnType(uint32_t)
    m3ApiReturn(0);
}
static m3ApiRawFunction(wasi_sizes) {
    m3ApiReturnType(uint32_t)
    m3ApiGetArgMem(uint8_t *, count)
    m3ApiGetArgMem(uint8_t *, size)
    m3ApiCheckMem(count, 4);
    m3ApiCheckMem(size, 4);
    memset(count, 0, 4);
    memset(size, 0, 4);
    m3ApiReturn(0);
}
static m3ApiRawFunction(wasi_clock) {
    m3ApiReturnType(uint32_t)
    m3ApiGetArg(uint32_t, which)
    m3ApiGetArg(uint64_t, precision)
    m3ApiGetArgMem(uint8_t *, dest)
    if (which > 3) m3ApiReturn(28);
    m3ApiCheckMem(dest, 8);
    Core *core = m3_GetUserData(runtime);
    uint64_t value = (clocked ? uptime_ticks : (uint64_t)core->tick) * 50000000;
    for (unsigned i = 0; i < 8; ++i) dest[i] = (uint8_t)(value >> (8*i));
    m3ApiReturn(0);
}
static m3ApiRawFunction(wasi_exit) { m3ApiTrap("guest requested exit"); }

static void link_wasi(IM3Module module) {
    const struct { const char *name, *signature; M3RawCall call; } entries[] = {
        {"environ_get","i(ii)",wasi_empty}, {"environ_sizes_get","i(ii)",wasi_sizes},
        {"clock_time_get","i(iIi)",wasi_clock}, {"proc_exit","v(i)",wasi_exit},
        {"fd_close","i(i)",wasi_denied}, {"fd_fdstat_get","i(ii)",wasi_denied},
        {"fd_fdstat_set_flags","i(ii)",wasi_denied}, {"fd_prestat_get","i(ii)",wasi_denied},
        {"fd_prestat_dir_name","i(iii)",wasi_denied}, {"fd_read","i(iiii)",wasi_denied},
        {"fd_renumber","i(ii)",wasi_denied}, {"fd_seek","i(iIii)",wasi_denied},
        {"fd_write","i(iiii)",wasi_denied}, {"path_open","i(iiiiiIIii)",wasi_denied},
        {"path_remove_directory","i(iii)",wasi_denied}, {"path_rename","i(iiiiii)",wasi_denied},
        {"path_unlink_file","i(iii)",wasi_denied},
        {"clock_res_get","i(ii)",wasi_denied},
        {"fd_advise","i(iIIi)",wasi_denied},
        {"fd_datasync","i(i)",wasi_denied},
        {"fd_filestat_set_size","i(iI)",wasi_denied},
        {"fd_filestat_set_times","i(iIIi)",wasi_denied},
        {"fd_pread","i(iiiIi)",wasi_denied},
        {"fd_pwrite","i(iiiIi)",wasi_denied},
        {"fd_readdir","i(iiiIi)",wasi_denied},
        {"fd_sync","i(i)",wasi_denied},
        {"path_create_directory","i(iii)",wasi_denied},
        {"path_filestat_set_times","i(iiiiIIi)",wasi_denied},
        {"path_link","i(iiiiiii)",wasi_denied},
        {"path_readlink","i(iiiiii)",wasi_denied},
        {"path_symlink","i(iiiii)",wasi_denied},
        {"poll_oneoff","i(iiii)",wasi_denied},
        {"random_get","i(ii)",wasi_denied},
        {"sched_yield","i()",wasi_denied},
        {"sock_accept","i(iii)",wasi_denied},
        {"sock_recv","i(iiiiii)",wasi_denied},
        {"sock_send","i(iiiii)",wasi_denied},
        {"sock_shutdown","i(ii)",wasi_denied}
    };
    for (unsigned i = 0; i < sizeof(entries)/sizeof(entries[0]); ++i) {
        M3Result err = m3_LinkRawFunction(module, "wasi_snapshot_preview1", entries[i].name,
                                          entries[i].signature, entries[i].call);
        if (err != m3Err_functionLookupFailed) require_ok(err);
    }
}
