/* WASI preview 1 has no command shell or anonymous temporary-file service. */
#include <errno.h>
#include <stdio.h>
#include <stdlib.h>
int system(const char *command) {
    if (!command) return 0;
    errno = ENOSYS;
    return -1;
}
char *tmpnam(char *buffer) {
    (void)buffer;
    errno = ENOSYS;
    return NULL;
}
FILE *tmpfile(void) {
    errno = ENOSYS;
    return NULL;
}
