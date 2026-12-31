// libGL que no dibuja: solo queda el trabajo del procesador. Cuenta órdenes en /tmp/w/gl.cnt (long[8]).
#define _GNU_SOURCE
#include <dlfcn.h>
#include <string.h>
#include <stdlib.h>
#include <stdio.h>
#include <fcntl.h>
#include <unistd.h>
#include <sys/mman.h>
static long *C; static void *real; static long nada[8];
enum {DIBUJOS, MULTI, SUBIDAS, BYTES, CAMBIOS, SWAPS, INDICES, TROZOS};
__attribute__((constructor)) static void ini(void){ int f=open("/tmp/w/gl.cnt",O_RDWR|O_CREAT,0644); if(f<0||ftruncate(f,64)){C=nada;return;} C=mmap(0,64,PROT_READ|PROT_WRITE,MAP_SHARED,f,0); if(C==MAP_FAILED)C=nada; memset(C,0,64); real=dlopen("libGL.so.1",RTLD_NOW|RTLD_GLOBAL);}
#define D(n) void n(void){C[DIBUJOS]++;}
#define M(n) void n(void){C[MULTI]++;}
#define N(n) void n(void){}
D(glDrawArraysInstanced) D(glDrawElementsInstanced) D(glDrawElementsInstancedBaseInstance) D(glDrawArraysInstancedBaseInstance) D(glDrawRangeElements) D(glDrawRangeElementsBaseVertex) D(glDrawElementsIndirect) D(glDrawArraysIndirect) D(glDispatchCompute) D(glDispatchComputeIndirect)
void glDrawArrays(unsigned m,int f,int n){C[DIBUJOS]++;C[INDICES]+=n;}
void glDrawElements(unsigned m,int n,unsigned t,const void*i){C[DIBUJOS]++;C[INDICES]+=n;}
void glDrawElementsBaseVertex(unsigned m,int n,unsigned t,const void*i,int b){C[DIBUJOS]++;C[INDICES]+=n;}
void glDrawElementsInstancedBaseVertex(unsigned m,int n,unsigned t,const void*i,int k,int b){C[DIBUJOS]++;C[INDICES]+=(long)n*k;}
void glDrawElementsInstancedBaseVertexBaseInstance(unsigned m,int n,unsigned t,const void*i,int k,int b,unsigned c){C[DIBUJOS]++;C[INDICES]+=(long)n*k;}
void glMultiDrawElementsBaseVertex(unsigned m,const int*n,unsigned t,const void*const*i,int k,const int*b){C[MULTI]++;C[TROZOS]+=k;for(int j=0;j<k;j++)C[INDICES]+=n[j];}
M(glMultiDrawElements) M(glMultiDrawArrays) M(glMultiDrawElementsIndirect) M(glMultiDrawArraysIndirect) M(glMultiDrawElementsIndirectCount)
N(glClear) N(glClearBufferfv) N(glClearBufferiv) N(glClearBufferuiv) N(glClearBufferfi) N(glClearNamedFramebufferfv) N(glClearNamedFramebufferfi) N(glClearTexImage) N(glClearTexSubImage) N(glBlitFramebuffer) N(glBlitNamedFramebuffer) N(glCopyTexSubImage2D) N(glCopyTextureSubImage2D) N(glCopyImageSubData) N(glGenerateTextureMipmap) N(glGenerateMipmap)
static void (*r_sub)(unsigned,long,long,const void*), (*r_nsub)(unsigned,long,long,const void*);
static void s_sub(unsigned t,long o,long n,const void*d){C[SUBIDAS]++;C[BYTES]+=n;r_sub(t,o,n,d);}
static void s_nsub(unsigned t,long o,long n,const void*d){C[SUBIDAS]++;C[BYTES]+=n;r_nsub(t,o,n,d);}
static void (*r_prog)(unsigned),(*r_bt)(unsigned,unsigned),(*r_btu)(unsigned,unsigned);
static void s_prog(unsigned p){C[CAMBIOS]++;r_prog(p);}
static void s_bt(unsigned a,unsigned b){C[CAMBIOS]++;r_bt(a,b);}
static void s_btu(unsigned a,unsigned b){C[CAMBIOS]++;r_btu(a,b);}
void glXSwapBuffers(void*d,unsigned long w){C[SWAPS]++; if(!getenv("NADA")){((void(*)(void*,unsigned long))dlsym(real,"glXSwapBuffers"))(d,w);}}
static void limpia(int*a){int*b=a; while(*a){ if(*a==0x20B2){a+=2;continue;} int bo=*a==4||*a==5||*a==6; (void)bo; *b++=*a++; } *b=0;}
/* Xvfb no ofrece ventanas sRGB: se quita la petición. */
void *glXChooseFBConfig(void*d,int s,const int*a,int*n){static void*(*r)(void*,int,const int*,int*); if(!r)r=dlsym(real,"glXChooseFBConfig"); int c[64],k=0; for(int i=0;a[i]&&k<60;i+=2){if(a[i]==0x20B2)continue; c[k++]=a[i];c[k++]=a[i+1];} c[k]=0; return r(d,s,c,n);}
void *glXChooseVisual(void*d,int s,int*a){static void*(*r)(void*,int,int*); if(!r)r=dlsym(real,"glXChooseVisual"); int c[64],k=0; for(int i=0;a[i]&&k<60;i++){if(a[i]==0x20B2){i++;continue;} c[k++]=a[i];} c[k]=0; return r(d,s,c);}
static int dibuja=-1;
static void *busca(const char*n){ if(dibuja<0) dibuja=getenv("NADA")==0;
  static void *(*g)(const char*); if(!g) g=dlsym(real,"glXGetProcAddressARB");
  static void *yo; if(!yo){Dl_info i; dladdr((void*)ini,&i); yo=dlopen(i.dli_fname,RTLD_NOW|RTLD_NOLOAD);}
  void *r=g(n); if(!r) return 0;
  if(!strcmp(n,"glBufferSubData")){r_sub=r;return s_sub;}
  if(!strcmp(n,"glNamedBufferSubData")){r_nsub=r;return s_nsub;}
  if(!strcmp(n,"glUseProgram")){r_prog=r;return s_prog;}
  if(!strcmp(n,"glBindTexture")){r_bt=r;return s_bt;}
  if(!strcmp(n,"glBindTextureUnit")){r_btu=r;return s_btu;}
  if(dibuja&&strncmp(n,"glX",3)) return r; void *m=dlsym(yo,n); if(dibuja&&!strcmp(n,"glXSwapBuffers")) return r; Dl_info i,j; if(m&&dladdr(m,&i)&&dladdr((void*)ini,&j)&&i.dli_fbase==j.dli_fbase) return m;
  return r;
}
void *glXGetProcAddressARB(const unsigned char*n){return busca((const char*)n);}
void *glXGetProcAddress(const unsigned char*n){return busca((const char*)n);}
