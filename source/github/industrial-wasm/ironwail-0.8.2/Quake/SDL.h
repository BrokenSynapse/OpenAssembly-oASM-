#pragma once
typedef int SDL_atomic_t;
#define SDL_assert(x) ((void)0)
// No background save thread in the guest. Retain Ironwail's error flag.
static inline int SDL_AtomicCAS(SDL_atomic_t *a,int b,int c){
 if(*a!=b)return 0;
 *a=c;return 1;
}
#define SDL_PRIu64 "llu"
#define SDL_PRIs64 "lld"
#define SDL_TriggerBreakpoint() __builtin_trap()
typedef struct {
	int		packetsize;
	int		edicts;
	int		visedicts;
	int		efrags;
	int		tempents;
	int		beams;
	int		dlights;
	int		gpu_upload;
} devstats_t;
extern devstats_t dev_stats, dev_peakstats;

//ohnfitz -- reduce overflow warning spam
typedef struct {
	double	packetsize;
	double	efrags;
	double	beams;
	double	varstring;
} overflowtimes_t;
extern overflowtimes_t dev_overflows; //this stores the last time overflow messages were displayed, not the last time overflows occured
#define CONSOLE_RESPAM_TIME 3 // seconds between repeated warning messages
