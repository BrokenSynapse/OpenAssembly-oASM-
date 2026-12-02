#ifndef DEVKIT_H
#define DEVKIT_H
#include <stdint.h>
#include <stddef.h>
typedef struct { unsigned char *data; unsigned size,cap; } Buffer;
int append(Buffer *b,const void *data,unsigned size);
int load_file(const char *name,Buffer *out);
void print_text(const char *s);
int process(const Buffer *binary,const Buffer *input,Buffer *out,int inspect);
int stitch_adapter(int op,int a,int b);
#endif
