/* Player settings for the patched 0.13.5 build: stick dead zones, field of view, weapon size and gun volume.
 * Adds rows to the game's Graphics, Audio & Network and Game Controls pages and raises gun sounds past their cap. */
#include "tables.h"
typedef unsigned long u64; typedef unsigned int u32; typedef unsigned char u8;
extern void *dlopen(const char*,int); extern void *dlsym(void*,const char*);
extern int open(const char*,int,...); extern long read(int,void*,u64); extern long pread(int,void*,u64,long);
extern long write(int,const void*,u64); extern int close(int); extern int rename(const char*,const char*);
extern int mprotect(void*,u64,int); extern int clock_gettime(int,long*); extern void *memset(void*,int,u64);
extern void *malloc(u64); extern void free(void*); extern int __android_log_write(int,const char*,const char*);

struct pad { short left, right; float fp_scale, follow_fov; u32 magic; long reserved; void *const *volatile hooks; };
typedef struct { int id, arg, enabled; char text[96], detail[128], hint[384]; } row_t;

enum { LEFT, RIGHT, FOV, WEAPON, GUNS, TAP, AIM, FLASH, COUNT };
#define TAP_TICKS 4 /* 133 ms from the first bullet to the second; the rifle's own rate is 3 ticks (a tick is 1/30 s) */
enum { CONTROLS = -1, GRAPHICS = 1, AUDIO = 3 }; /* the PC settings page a row is on; CONTROLS is Halo's own page */
static const struct { int page; const char *key, *label, *about; int low, high, step, fallback; } k_rows[COUNT] = {
    { CONTROLS, "left", "LEFT STICK DEAD ZONE", "How far the left stick moves before the game responds. Raise it if you drift. Press left or right to change it.", 0, 50, 1, 5 },
    { CONTROLS, "right", "RIGHT STICK DEAD ZONE", "How far the right stick moves before the game responds. Raise it if your aim drifts. Press left or right to change it.", 0, 50, 1, 5 },
    { GRAPHICS, "fov", "Field of View", "Wider shows more to the sides. 70 is standard. First person and vehicles only. Applies now.", 60, 120, 1, 70 },
    { GRAPHICS, "weapon", "Weapon Size", "Standard keeps your weapon the same size at any field of view. Applies now.", 0, 1, 1, 1 },
    { AUDIO, "guns", "Louder Guns", "Makes only the guns you fire louder, vehicle guns included. 1x is standard. High settings sound grittier.", 100, 1000, 100, 200 },
    { CONTROLS, "tap", "IMPROVE AR SINGLE SHOT DELAY", "Makes it easier to fire one bullet at a time with the assault rifle. Off is standard.", 0, 1, 1, 1 },
    { CONTROLS, "aim", "AIM STYLE", "Halo CE turns, sticks to enemies and bends bullets toward them the way Halo CE does. When you play together, everyone must use the same style.", 0, 1, 1, 0 },
    { GRAPHICS, "flash", "Flashlight", "Realistic: tap for a soft helmet light on or off. Hold for the spotlight on your assault rifle or shotgun, on or off.", 0, 1, 1, 0 },
};
static int g_value[COUNT];
static char *g_base;
static struct pad *g_pad;
static char g_file[512], g_maps[32768];

static u64 len(const char *s) { u64 n = 0; while (s[n]) n++; return n; }
static void put(char *out, u64 cap, const char *s) { u64 n = len(out); while (*s && n + 1 < cap) out[n++] = *s++; out[n] = 0; }
static void put_int(char *out, u64 cap, int v) { char b[12]; int i = 11; b[11] = 0; do b[--i] = '0' + v % 10; while (v /= 10); put(out, cap, b + i); }
static char lower(char c) { return c >= 'A' && c <= 'Z' ? c + 32 : c; }

static void publish(void)
{
    const int fov = g_value[FOV];
    g_pad->left = (short)((32767 * g_value[LEFT] + 50) / 100);
    g_pad->right = (short)((32767 * g_value[RIGHT] + 50) / 100);
    g_pad->fp_scale = (float)fov / 70.0f;
    g_pad->follow_fov = (float)fov * 0.01745329252f;
    *(volatile float *)(g_base + 0x12f6350) = g_value[WEAPON] ? k_weapon[fov - 60] : 0.88f;
}
static volatile int g_trying; /* rows whose value is not saved until it has worked, by bit */
static void save(void)
{
    char text[256], tmp[520];
    text[0] = tmp[0] = 0;
    for (int i = 0; i < COUNT; i++) {
        put(text, sizeof text, k_rows[i].key); put(text, sizeof text, "=");
        put_int(text, sizeof text, g_trying >> i & 1 ? 0 : g_value[i]); put(text, sizeof text, "\n");
    }
    put(tmp, sizeof tmp, g_file); put(tmp, sizeof tmp, ".new");
    int fd = open(tmp, 01 | 0100 | 01000, 0600); /* O_WRONLY|O_CREAT|O_TRUNC */
    if (fd < 0) return;
    const long n = (long)len(text);
    const int ok = write(fd, text, n) == n;
    if (close(fd) == 0 && ok) rename(tmp, g_file);
}

/* ---- gun sounds: tag indices by name, read from the current map file ---- */
static u8 g_guns[0x10000 / 8], g_rifle[0x10000 / 8]; /* gun sounds; assault rifle weapons */
static volatile int g_gun_count, g_boosted, g_left;
static volatile int g_own[4][5]; /* each local player's unit and the weapons it carries */
static u32 g_scanned;
static u8 g_lock;

static int has(const char *s, const char *end, const char *word)
{
    const u64 n = len(word);
    for (; s + n <= end; s++) {
        u64 i = 0;
        while (i < n && lower(s[i]) == word[i]) i++;
        if (i == n) return 1;
    }
    return 0;
}
static int starts(const char *s, const char *end, const char *word)
{
    const u64 n = len(word);
    return s + n <= end && has(s, s + n, word);
}
static int is_gun_name(const char *s, const char *end)
{
    if (starts(s, end, "sound\\weapons\\")) {
        static const char *const others[] = { "impacts_riccs", "equipment", "assault_bomb", "ball\\", "flag\\", "frag_grenade",
            "plasma_grenade", "claymore_grenade", "firebomb", "energy_sword", "gravity_hammer" };
        s += 14;
        for (u64 i = 0; i < sizeof others / sizeof *others; i++) if (starts(s, end, others[i])) return 0;
        return 1;
    }
    if (starts(s, end, "sound\\vehicles\\"))
        return !has(s, end, "damage_effects") && !has(s, end, "expl") &&
            (has(s, end, "fire") || has(s, end, "gun") || has(s, end, "cannon") || has(s, end, "turret"));
    return 0;
}
static int is_rifle_name(const char *s, const char *end)
{
    return starts(s, end, "objects\\weapons\\") && has(s, end, "\\assault_rifle\\assault_rifle");
}
static int read_all(int fd, void *to, u64 size, long at)
{
    for (u64 done = 0; done < size;) {
        const long n = pread(fd, (char *)to + done, size - done, at + (long)done);
        if (n <= 0) return 0;
        done += (u64)n;
    }
    return 1;
}
static u32 be(const char *p, u32 at) { u32 v; __builtin_memcpy(&v, p + at, 4); return __builtin_bswap32(v); }
/* Opens the loaded map's own file and reads its header into `head`: the one whose tag count, name table size and checksum
 * are the loaded map's, whatever the file is called. Returns the file, or -1. */
static int open_map(char *head)
{
    char path[1024];
    const char *loaded = g_base + 0x142a978;
    const u32 count = *(const u32 *)(loaded + 0x2b4), size = *(const u32 *)(loaded + 0x2bc), sum = *(const u32 *)(loaded + 0x320);
    for (const char *p = g_maps; *p;) {
        const char *e = p; while (*e && *e != '\n') e++;
        const u64 length = (u64)(e - p);
        if (length && length < sizeof path) {
            for (u64 i = 0; i < length; i++) path[i] = p[i];
            path[length] = 0;
            const int fd = open(path, 0);
            if (fd >= 0) {
                if (read_all(fd, head, 0x500, 0) && be(head, 0) == 0x68656164u && be(head, 4) == 11 && be(head, 0x2b4) == count &&
                    be(head, 0x2bc) == size && (be(head, 0x320) == sum || __builtin_bswap32(be(head, 0x320)) == sum)) return fd;
                close(fd);
            }
        }
        p = *e ? e + 1 : e;
    }
    return -1;
}
static int g_scan_state, g_retry;
static void scan_map(void)
{
    char name[33], line[160];
    int found = 0, state = 0;
    for (int i = 0; i < 32; i++) name[i] = g_base[0x142ab04 + i];
    name[32] = 0;
    g_gun_count = g_boosted = g_left = 0;
    memset(g_guns, 0, sizeof g_guns);
    memset(g_rifle, 0, sizeof g_rifle);
    char *head = malloc(0x500), *names = 0; u32 *index = 0;
    int fd = -1;
    if (head && (fd = open_map(head)) >= 0) {
        const u32 count = be(head, 0x2b4), size = be(head, 0x2bc), base = be(head, 0x46c);
        state = 1;
        if (count && count <= 0x10000 && size && size <= 0x2000000) {
            index = malloc((u64)count * 4); names = malloc(size);
            if (index && names && read_all(fd, index, (u64)count * 4, (long)(u32)(base + be(head, 0x2c0))) &&
                read_all(fd, names, size, (long)(u32)(base + be(head, 0x2b8)))) {
                state = 2;
                for (u32 i = 0; i < count; i++) {
                    const u32 at = __builtin_bswap32(index[i]);
                    if (at >= size) continue;
                    const char *e = names + at; while (e < names + size && *e) e++;
                    if (is_gun_name(names + at, e)) { g_guns[i >> 3] |= (u8)(1 << (i & 7)); found++; }
                    if (is_rifle_name(names + at, e)) g_rifle[i >> 3] |= (u8)(1 << (i & 7));
                }
            }
        }
    }
    if (fd >= 0) close(fd);
    free(index); free(names); free(head);
    g_scan_state = state;
    __atomic_store_n(&g_gun_count, found, __ATOMIC_RELEASE);
    line[0] = 0;
    put(line, sizeof line, "map "); put(line, sizeof line, name); put(line, sizeof line, " state "); put_int(line, sizeof line, state);
    put(line, sizeof line, " gun tags "); put_int(line, sizeof line, found);
    __android_log_write(4, "Halo3Tuning", line);
}
/* The loaded map: its name and checksum together. 0 while a map is unloaded or half loaded, when it has no name yet. */
static u32 map_key(void)
{
    u32 key = *(volatile u32 *)(g_base + 0x142ac98) ^ 2166136261u;
    if (!g_base[0x142ab04]) return 0;
    for (int i = 0; i < 32 && g_base[0x142ab04 + i]; i++) key = (key ^ (u8)g_base[0x142ab04 + i]) * 16777619u;
    return key ? key : 1;
}
static void ensure_scanned(void)
{
    const u32 key = map_key();
    if (!key) return;
    if (key == __atomic_load_n(&g_scanned, __ATOMIC_ACQUIRE) && (g_scan_state == 2 || g_retry <= 0)) return;
    if (__atomic_test_and_set(&g_lock, __ATOMIC_ACQUIRE)) return; /* another thread is on it */
    if (key != g_scanned) { g_retry = 2000; scan_map(); __atomic_store_n(&g_scanned, key, __ATOMIC_RELEASE); }
    else if (g_scan_state != 2 && --g_retry % 400 == 0) scan_map(); /* the file could not be read: five more tries */
    __atomic_clear(&g_lock, __ATOMIC_RELEASE);
}
/* What the loaded tags themselves say, which needs no file. */
static const char *tag_memory(u32 at) { return (*(const char *const *const *)(g_base + 0x12775c0))[at >> 16] + at; }
static const char *tag_get(u32 tag)
{
    const char *instances = *(const char *const *)(g_base + 0x142d980);
    const u32 at = instances ? *(const u32 *)(instances + (u64)tag * 8 + 4) : 0;
    return at ? tag_memory(at) : 0;
}
static int is_gun_sound(u32 tag)
{
    if (__atomic_load_n(&g_gun_count, __ATOMIC_ACQUIRE)) return g_guns[tag >> 3] >> (tag & 7) & 1;
    const char *sound = tag_get(tag);
    return sound && (sound[2] == 4 || sound[2] == 15); /* sound classes weapon_fire, weapon_fire_lod */
}
/* The kill type of a weapon's first barrel, which tells the weapons apart (16 assault rifle); -1 without one. */
static int barrel_type(const char *weapon)
{
    if (!weapon || !*(const u32 *)(weapon + 0x45c) || !*(const u32 *)(weapon + 0x460)) return -1;
    return (u8)tag_memory(*(const u32 *)(weapon + 0x460))[0x94];
}
static int is_rifle(u32 tag)
{
    if (g_rifle[tag >> 3] >> (tag & 7) & 1) return 1;
    return barrel_type(tag_get(tag)) == 16;
}
/* ---- hooks ---- */
#define ORIG(n) (g_base + 0x9b8264 + 28 * (n) + 20)
/* Whether a playing gun sound is a local player's own. The game plays those "in the head" (mode 0 in the high half of +0x23)
 * rather than at a place in the world, or, for some loops, at a place relative to the listener (+0x20 bit 0). A few sounds
 * are always placed in the world; for those, the object they come from (+0x10) is one of the player's. Those a muzzle effect
 * plays name no gun at all, so there the place decides: within arm's reach (0.6 units, 1.8 m) of the player's ears. */
static int at_listener(const char *sound)
{
    const char *listeners = *(const char *const *)(g_base + 0x2395e90);
    const int index = *(const signed char *)(sound + 0xbd);
    if (!listeners || index < 0 || index > 3 || sound[0x22] || (*(const unsigned short *)(sound + 0x20) & 3)) return 0;
    const char *l = listeners + 0xac + 0x50 * index;
    if (!l[0xa]) return 0;
    const float *p = (const float *)(sound + 0x2c), *q = (const float *)(l + 0x34);
    const float x = p[0] - q[0], y = p[1] - q[1], z = p[2] - q[2];
    return x * x + y * y + z * z < 0.36f;
}
static int own_sound(const char *sound)
{
    if (!(*(const u8 *)(sound + 0x23) >> 4)) return 1;
    if (sound[2]) return (*(const unsigned short *)(sound + 0x20) & 1) || at_listener(sound);
    const int object = *(const int *)(sound + 0x10);
    for (int i = 0; object != -1 && object != 0 && i < 20; i++) if (g_own[i / 5][i % 5] == object) return 1;
    return object == -1 && at_listener(sound);
}
__attribute__((visibility("hidden"))) float boosted(const char *sound, float decibels)
{
    const int v = g_value[GUNS];
    if (v == 100) return decibels;
    ensure_scanned();
    const u32 tag = *(const unsigned short *)(sound + 0xc);
    if (!is_gun_sound(tag)) return decibels;
    if (!own_sound(sound)) { __atomic_fetch_add(&g_left, 1, __ATOMIC_RELAXED); return decibels; }
    __atomic_fetch_add(&g_boosted, 1, __ATOMIC_RELAXED);
    return decibels + k_db[v / 100 - 1];
}
/* The game's master limiter holds the whole mix at -1 dBFS and starts at -6, so a gun already at full level comes out the
 * same however far it is turned up: the limiter takes the gain straight back. What makes it louder is more body under the
 * same peak. No other single sound passes 0 dB, so a voice above that is one of the player's guns: bend its samples into full scale. */
__attribute__((visibility("hidden"))) void shape_voice(char *voice)
{
    const float volume = *(const float *)(voice + 0x19f4), before = *(const float *)(voice + 0x19f8);
    const int channels = *(const int *)(voice + 0x30);
    float *mix = *(float **)(voice + 0x1988);
    if (g_value[GUNS] == 100 || !(volume > 1.0f || before > 1.0f) || channels < 1 || channels > 8 || !mix) return;
    for (int i = 0; i < 256 * channels; i++) {
        const float x = mix[i], a = x < 0.0f ? -x : x;
        float u = (a - 0.5f) * 2.0f; /* straight to half scale, then a tanh curve that levels off at full scale */
        u = u > 3.0f ? 3.0f : u;
        const float bent = 0.5f + 0.5f * (u * (27.0f + u * u) / (27.0f + 9.0f * u * u));
        const float y = a > 0.5f ? bent : a;
        mix[i] = x < 0.0f ? -y : y;
    }
}
/* ---- Aim Style: Halo CE's look speed-up and aim assist, written over the loaded map's own numbers ----
 * The stick's response curve is the same in both games. CE's numbers are from its a30.map and bloodgulch.map. A CE weapon
 * helps fully up to half its range. Weapons CE did not have get longer and wider help in the proportion of the assault
 * rifle's; turrets, vehicles, blades and the lock-on launchers' lock keep their own. */
#define DEG 0.01745329252f
#define CE_PEG 0.85f /* only Halo CE's numbers have it: tells whether the loaded map has been changed */
static struct { float *at, was; } g_saved[512];
static int g_saves;
/* The game makes most of a loaded map's numbers read-only. The page is opened and left open: everything else only reads it,
 * and the game sets the access again itself whenever it loads a map there. 16 KB suits phones with 4 KB pages too. */
static int store_number(float *at, float value)
{
    if (mprotect((void *)((u64)at & ~0x3fffull), 0x4000, 3)) return 0; /* PROT_READ|PROT_WRITE */
    __atomic_store((u32 *)at, (u32 *)&value, __ATOMIC_RELAXED);
    return 1;
}
static int set_number(float *at, float value)
{
    if (g_saves >= 512) return 0;
    const float was = *at;
    if (!store_number(at, value)) return 0;
    g_saved[g_saves].at = at; g_saved[g_saves++].was = was;
    return 1;
}
static void ce_weapon(char *weapon)
{
    static const struct { u8 type; float angle, range, slow_angle, slow_range; } k[] = {
        { 5, 3, 30, 6, 30 }, { 6, 5, 20, 12, 20 }, { 7, 6, 25, 12, 25 }, { 10, 5, 25, 12, 25 }, { 13, 6, 15, 12, 15 },
        { 14, 1, 35, 2, 35 }, { 15, 1, 35, 2, 35 }, { 16, 6, 25, 12, 25 }, { 20, 0, 0, 12, 35 } };
    const int type = barrel_type(weapon);
    float *a = (float *)(weapon + 0x348); /* angle, range, full range of bullet help; the same of the slow-down */
    int i = 0;
    while (i < (int)(sizeof k / sizeof *k) && k[i].type != type) i++;
    if (i < (int)(sizeof k / sizeof *k)) {
        if (k[i].range > 0.0f) { set_number(a, k[i].angle * DEG); set_number(a + 1, k[i].range); set_number(a + 2, k[i].range * 0.5f); }
        set_number(a + 3, k[i].slow_angle * DEG); set_number(a + 4, k[i].slow_range); set_number(a + 5, k[i].slow_range * 0.5f);
    } else if (type == 8 || type == 9 || type == 11 || type == 12 || type == 17 || type == 18 || type == 22) {
        set_number(a, a[0] * 1.2f); set_number(a + 1, a[1] * (25.0f / 15.0f)); set_number(a + 2, a[2] * (25.0f / 15.0f));
        set_number(a + 3, a[3] * 1.2f); set_number(a + 4, a[4] * 1.25f); set_number(a + 5, a[5] * 1.25f);
    } else return;
    const u32 barrels = *(const u32 *)(weapon + 0x45c);
    for (u32 b = 0; b < barrels && b < 4; b++) { /* no slower turning while firing */
        float *cap = (float *)(tag_memory(*(const u32 *)(weapon + 0x460)) + 0x134 * b + 0x48);
        if (cap[0] != 0.0f) set_number(cap, 0.0f);
        if (cap[1] != 0.0f) set_number(cap + 1, 0.0f);
    }
}
/* Runs on the game's thread every frame, before a player's aim is worked out from the next input. */
static void aim_style(void)
{
    static u32 seen; static int globals_tag = -1;
    const u32 *header = *(const u32 *const *)(g_base + 0x142d978); /* groups: count, address; tags: count, address */
    const u32 key = map_key();
    if (!key || !header || header[2] > 0x10000u) return;
    const char *instances = *(const char *const *)(g_base + 0x142d980), *groups = tag_memory(header[1]);
    if (!instances) return;
#define GROUP(i) (*(const unsigned short *)(instances + (u64)(i) * 8) < header[0] ? \
    *(const u32 *)(groups + (u64)*(const unsigned short *)(instances + (u64)(i) * 8) * 16) : 0)
    if (key != seen) {
        globals_tag = -1;
        for (u32 i = 0; i < header[2] && globals_tag < 0; i++) if (GROUP(i) == 0x6d617467u) globals_tag = (int)i; /* matg */
        seen = key;
    }
    const char *globals = globals_tag < 0 ? 0 : tag_get((u32)globals_tag);
    if (!globals || !*(const u32 *)(globals + 0x104) || !*(const u32 *)(globals + 0x108)) return;
    float *control = (float *)tag_memory(*(const u32 *)(globals + 0x108));
    const int applied = control[0x48 / 4] == CE_PEG;
    if (applied == g_value[AIM]) return;
    if (applied) { /* put the map's own numbers back, the speed-up's mark last */
        while (g_saves > 0) { g_saves--; store_number(g_saved[g_saves].at, g_saved[g_saves].was); }
        return;
    }
    static int refused, proven;
    if (refused || !(control[0x4c / 4] > 0.0f)) return;
    /* The first time after a start, the file says Halo 3 until this has worked: a crash here cannot come back every start. */
    if (!proven) { __atomic_or_fetch(&g_trying, 1 << AIM, __ATOMIC_RELAXED); save(); }
    g_saves = 0;
    if (!set_number(control + 0x48 / 4, CE_PEG)) {
        refused = 1; __atomic_and_fetch(&g_trying, ~(1 << AIM), __ATOMIC_RELAXED); g_value[AIM] = 0; save();
        __android_log_write(5, "Halo3Tuning", "Aim Style: the map's numbers cannot be changed");
        return;
    }
    set_number(control + 0x4c / 4, 1.0f); set_number(control + 0x50 / 4, 3.0f); /* sideways: up to 3x over a second */
    set_number(control + 0x58 / 4, 1.0f);                                       /* up and down: none */
    set_number(control, 0.6f); set_number(control + 1, 0.7f); set_number(control + 2, 0.5f);
    for (u32 i = 0; i < header[2]; i++) if (GROUP(i) == 0x77656170u) { /* weap */
        char *weapon = (char *)tag_get(i);
        if (weapon) ce_weapon(weapon);
    }
#undef GROUP
    if (!proven) { proven = 1; __atomic_and_fetch(&g_trying, ~(1 << AIM), __ATOMIC_RELAXED); save(); }
}
/* ---- the flashlight ----
 * The game draws it as a "simple light": every frame each view fills a list of up to 16 cones of light, and its shaders add
 * them up on everything in sight. When it comes to the player's own flashlight, which it has just put exactly at the frame's
 * camera, ours go into the list instead: a flood from the helmet and a spotlight from the gun. Nothing of the map changes. */
enum { NOT_ONE, OTHERS, OWN };
static float root(float x) { __asm__("fsqrt %s0, %s1" : "=w"(x) : "w"(x)); return x; }
static float dot(const float *a, const float *b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }
static int unit(float *v)
{
    const float n = root(dot(v, v));
    if (!(n > 1e-4f && n < 1e4f)) return 0;
    for (int i = 0; i < 3; i++) v[i] /= n;
    return 1;
}
/* A flashlight by its numbers in the map: the Chief's, as its owner sees it (OWN), or anybody else's, a marine's gun light too. */
static int is_flashlight(const char *light)
{
    const float *f = (const float *)light;
    const u32 flags = *(const u32 *)light;
    if (*(const short *)(light + 4) != 1 || !(f[3] > 0.099f && f[3] < 0.101f)) return NOT_ONE;
    if (f[2] == 7.0f && f[5] > 1.04f && f[5] < 1.05f && f[28] == 6.0f) return (flags & 0x84) == 0x84 ? OWN : OTHERS;
    return f[2] == 8.0f && f[5] > 0.87f && f[5] < 0.88f && f[28] == 1.0f ? OTHERS : NOT_ONE;
}
/* Which of their two lights each player on this device has asked for. The game itself only knows whether any is on. */
enum { HELMET = 1, GUN = 2 };
static volatile int g_mode[4] = { HELMET, HELMET, HELMET, HELMET };
static volatile int g_hand[4] = { -1, -1, -1, -1 }; /* the gun in their hands */
static volatile int g_presses, g_fitted, g_helmet_drawn, g_spot_drawn, g_spot_by_gun; /* for the menu's status line */
static struct held { double seen; float aim[3], rest[3], last[3], steady, helmet, spot, power, close, beam; int falling, gun, started; } g_held[4];
static volatile int g_around = -1; /* how bright it is around the player, in hundredths; for the menu's status line */
static double now(void) { long t[2] = { 0, 0 }; clock_gettime(1, t); return (double)t[0] + (double)t[1] * 1e-9; } /* CLOCK_MONOTONIC */

/* 3700 K, slightly to the rosy side of a glowing wire's color, as an eye used to 5000 K sees it; of brightness 1 */
static const float k_warm[3] = { 1.3208f, 0.9365f, 0.6908f };
/* A cone of light: how bright, how far (3.05 m units), the size of its source, the cosine of its half angle, how sharply it
 * gathers in the middle. */
struct cone { float bright, reach, size, edge, gather; };
static const struct cone k_flood = { 4.5f, 12.0f, 6.0f, 0.642788f, 1.0f }; /* 100 degrees */
static const struct cone k_core = { 220.0f, 34.0f, 28.0f, 0.995227f, 1.2f }; /* 11.2 degrees */
/* The source is small here, so this one brightens with the square of closeness right up to the gun. */
static const struct cone k_spill = { 22.0f, 26.0f, 0.5f, 0.970296f, 2.0f }; /* 28 degrees */
/* The bright middle's share of the same, on top of k_core and gone by 10.7 m so that the far end stays as it is: white-hot on
 * anything near the gun. */
static const struct cone k_close = { 64.7f, 3.5f, 0.2575f, 0.995227f, 1.2f }; /* 18 times as bright at 1.5 m as with k_core alone, 8 times at 3 m */
#define LIST_COUNT 0x1044
#define LIST_FIRST 0x1098
static int add_cone(char *list, const float *at, const float *ahead, const struct cone *k, float scale)
{
    int *count = (int *)(list + LIST_COUNT);
    if (*count < 0 || *count > 15) return 0;
    float *e = (float *)(list + LIST_FIRST + 80 * (u64)(*count)++);
    const float far = k->reach * k->reach;
    for (int i = 0; i < 3; i++) { e[i] = at[i]; e[4 + i] = -ahead[i]; e[8 + i] = k_warm[i] * k->bright * scale / k->size; }
    e[3] = k->size; e[7] = 0.0f; e[11] = k->gather;
    e[12] = k->size * (k->size + far) / far; e[13] = 1.0f / (1.0f - k->edge); e[14] = -k->size / far; e[15] = -e[13] * k->edge;
    e[16] = far;
    return 1;
}
/* The barrel of the gun in a player's hands and the light on it, from the first-person model as it is posed for this frame, so
 * they follow the gun through reloads, melees and all. Both relative to the eye: ahead, left, up. */
#define FIRST_PERSON 0x128cfd0
static int find_barrel(int gun, float *barrel, float *at)
{
    char *const *users = ((char *const *(*)(void *))(g_base + 0x122f41c))(g_base + FIRST_PERSON);
    const char *user = 0;
    for (int i = 0; users && *users && gun != -1 && i < 4 && !user; i++) {
        const char *u = *users + 0x2430 * i;
        if (*(const int *)(u + 0x3c) == gun || *(const int *)(u + 0x11f8) == gun) user = u;
    }
    if (!user) return 0;
    struct { int words[64]; } marker;
    memset(&marker, 0, sizeof marker);
    /* the muzzle; the game will not look a light's place up in this model */
    if (!(((int (*)(int, int, void *, int))(g_base + 0xa037b8))(gun, 0xca, &marker, 1) & 0xffff)) return 0;
    const float *m = (const float *)&marker.words[14] + 1, *eye = (const float *)(user + 0x23f4); /* ahead, left, up, position */
    float off[3];
    for (int i = 0; i < 3; i++) off[i] = m[9 + i] - eye[9 + i];
    for (int i = 0; i < 3; i++) { barrel[i] = dot(m, eye + 3 * i); at[i] = dot(off, eye + 3 * i); }
    return unit(barrel) && dot(at, at) < 4.0f;
}
/* How far below the middle of the view the reticle is, as a slope: the camera looks a little above where the player aims, by an
 * amount that goes with the field of view and zoom. The same number the game draws the reticle by. */
#define OBSERVERS 0x128ca18
static float reticle_drop(int player)
{
    char *const *observers = ((char *const *(*)(void *))(g_base + 0x122f41c))(g_base + OBSERVERS);
    const float drop = observers && *observers ? *(const float *)(*observers + 0x3d0 * player + 0x180) : 0.1f;
    return drop >= 0.0f && drop < 0.6f ? drop : 0.1f;
}
/* Turns v by the shortest turn that takes `from` to `to`. */
static void turn(const float *from, const float *to, const float *v, float *out)
{
    const float w[3] = { from[1] * to[2] - from[2] * to[1], from[2] * to[0] - from[0] * to[2], from[0] * to[1] - from[1] * to[0] };
    const float c = dot(from, to), k = c > -0.99f ? dot(w, v) / (1.0f + c) : 0.0f;
    out[0] = v[0] * c + w[1] * v[2] - w[2] * v[1] + w[0] * k;
    out[1] = v[1] * c + w[2] * v[0] - w[0] * v[2] + w[1] * k;
    out[2] = v[2] * c + w[0] * v[1] - w[1] * v[0] + w[2] * k;
}
/* Where the spotlight is and points, relative to the eye. It is fixed to the gun: wherever the barrel turns, it turns. Guns are
 * not held quite straight, so it is set, as a real one would be, to meet the reticle 24 m out while the gun is at rest;
 * what that pose is, it learns whenever the barrel has been still for a moment near straight ahead. */
static void point_spot(struct held *h, int gun, float drop, float dt, float *at, float *ahead)
{
    float barrel[3] = { 1.0f, 0.0f, 0.0f };
    at[0] = 0.15f; at[1] = -0.07f; at[2] = -0.05f; /* without a gun to be found: beside the eyes, at the crosshair */
    const int found = find_barrel(gun, barrel, at);
    if (found) g_spot_by_gun++;
    else for (int i = 0; i < 3 && h->started; i++) barrel[i] = h->rest[i];
    const int near = barrel[0] > 0.9f; /* 26 degrees */
    if (!h->started || h->gun != gun) {
        for (int i = 0; i < 3; i++) { h->rest[i] = near ? barrel[i] : i ? 0.0f : 1.0f; h->last[i] = barrel[i]; }
        h->steady = 0.0f;
        h->started = 1;
        h->gun = gun;
    }
    if (dt > 0.0f) {
        const float moved = 1.0f - dot(barrel, h->last); /* half the angle squared: 10 degrees a second is still */
        h->steady = near && moved < 0.0152f * dt * dt + 1e-6f ? h->steady + dt : 0.0f;
        for (int i = 0; i < 3; i++) h->last[i] = barrel[i];
        if (found && h->steady > 0.5f) for (int i = 0; i < 3; i++) h->rest[i] += (barrel[i] - h->rest[i]) * (dt / (0.3f + dt));
        if (!unit(h->rest)) { h->rest[0] = 1.0f; h->rest[1] = h->rest[2] = 0.0f; }
    }
    float target[3] = { 8.0f - at[0], -at[1], -8.0f * drop - at[2] };
    unit(target);
    turn(h->rest, target, barrel, ahead);
    if (!unit(ahead)) for (int i = 0; i < 3; i++) ahead[i] = target[i];
}
/* One step of a light's brightness towards what is asked. The game takes 0.2 s to light it and 0.8 s to put it out, in steps of
 * a tick; ours takes about 0.1 and 0.25, smoothly. `power`: how far on the game has it. */
static float fade(float level, float power, int falling, int wanted, float dt)
{
    float to = !wanted ? 0.0f : falling ? 1.0f - (1.0f - power) * 3.0f : power * 2.0f;
    to = to < 0.0f ? 0.0f : to > 1.0f ? 1.0f : to;
    return level + (to - level) * (dt / ((wanted ? 0.025f : 0.07f) + dt));
}
/* ---- how bright it is around the player ----
 * The light the level's lightmaps cast on them, which the game keeps for whatever they are part of (themselves, or the vehicle
 * they ride) to draw it by. It is in the same units as the lights, and no flashlight is in it. In Sierra 117 caves are under
 * 0.1, shade is 0.2 to 0.5 and sunlight 2 to 3. Negative when not known. */
#define OBJECTS 0x12d5f90
#define RENDER_STATE_OF 0x12d5f30 /* by object */
#define RENDER_STATES 0x12f4e38
static const char *object_memory(const char *headers, int object) { return tag_memory(*(const u32 *)(headers + (u64)(object & 0xffff) * 16 + 12)); }
static float light_around(int object)
{
    const char *(*const local)(void *) = (const char *(*)(void *))(g_base + 0x122f41c);
    const char *objects = *(const char *const *)local(g_base + OBJECTS), *of = *(const char *const *)local(g_base + RENDER_STATE_OF);
    const char *states = *(const char *const *)local(g_base + RENDER_STATES);
    if (object == -1 || !objects || !of || !states) return -1.0f;
    const char *headers = *(const char *const *)(objects + 0x48);
    if (!headers) return -1.0f;
    for (int i = 0; ; i++) { /* up to what carries them */
        if (i == 8 || !*(const u32 *)(headers + (u64)(object & 0xffff) * 16 + 12)) return -1.0f;
        const int above = *(const int *)(object_memory(headers, object) + 0x10);
        if (above == -1) break;
        object = above;
    }
    const int index = *(const int *)(of + (u64)(object & 0xffff) * 4);
    const char *all = *(const char *const *)(states + 0x48);
    if (index == -1 || (index & 0xffff) >= 2048 || !all) return -1.0f;
    const char *state = all + (u64)(index & 0xffff) * 0x4d8;
    if (*(const int *)(state + 8) != object || !state[3]) return -1.0f;
    const float v = 0.2126f * *(const float *)(state + 0x268) + 0.7152f * *(const float *)(state + 0x2f8) + 0.0722f * *(const float *)(state + 0x388);
    return v >= 0.0f && v < 1000.0f ? v : -1.0f;
}
/* The brighter it is, the less a flashlight shows. `close` is for what it does near the gun, `beam` for its plain beam, which
 * only sunlight drowns. In full sun a faint hotspot is left. */
static float cube_fall(float x, float half, float least) { const float q = x / half, v = 1.0f / (1.0f + q * q * q); return root(root(v > least ? v : least)); } /* the roots: a quarter as many stops */
#define EYES 0.18f /* seconds; most of the way in half a second */
static void dim(struct held *h, int object, float dt, int fresh)
{
    const float v = light_around(object);
    if (!(h->close > 0.0f)) { h->close = h->beam = 1.0f; fresh = 1; }
    if (v < 0.0f) return; /* as it was */
    g_around = (int)(v * 100.0f + 0.5f);
    const float k = fresh ? 1.0f : dt / (EYES + dt);
    h->close += (cube_fall(v, 0.35f, 0.003f) - h->close) * k;
    h->beam += (cube_fall(v, 1.1f, 0.15f) - h->beam) * k;
}
#define LAG 0.045f          /* seconds */
#define LAG_COS 0.99813480f /* the helmet's beam is never more than 3.5 degrees behind the eyes */
#define LAG_SIN 0.06104854f
/* In place of the game's own entry in a view's list. Returns 1 when it has been taken care of. */
__attribute__((visibility("hidden"))) int simple_light(const char *light, const char *definition, char *list, float scale)
{
    static int shown;
    if (g_value[FLASH] != 1) return 0;
    const int kind = is_flashlight(definition);
    if (kind == NOT_ONE) return 0;
    if (!(g_trying >> FLASH & 1) && !shown) { __atomic_or_fetch(&g_trying, 1 << FLASH, __ATOMIC_RELAXED); save(); }
    if (shown < 30 && ++shown == 30) { __atomic_and_fetch(&g_trying, ~(1 << FLASH), __ATOMIC_RELAXED); save(); }
    const float *f = (const float *)definition, *color = (const float *)(light + 0xcc), *at = (const float *)(light + 0x7c);
    float ahead[3], up[3], left[3];
    for (int i = 0; i < 3; i++) { ahead[i] = ((const float *)(light + 0xa4))[i]; up[i] = ((const float *)(light + 0xb0))[i]; }
    if (!unit(ahead)) return 0;
    if (kind == OTHERS) { /* as the game has it, but for the color */
        const float bright = 0.2126f * color[0] + 0.7152f * color[1] + 0.0722f * color[2];
        const struct cone k = { bright, f[2], f[28], f[2] == 7.0f ? 0.8660254f : 0.9063078f, 1.0f };
        return add_cone(list, at, ahead, &k, scale);
    }
    const float lean = dot(up, ahead);
    for (int i = 0; i < 3; i++) up[i] -= ahead[i] * lean;
    if (!unit(up)) return 0;
    left[0] = up[1] * ahead[2] - up[2] * ahead[1]; left[1] = up[2] * ahead[0] - up[0] * ahead[2]; left[2] = up[0] * ahead[1] - up[1] * ahead[0];
    int player = 0;
    const int owner = *(const int *)(light + 0x44);
    for (int i = 0; i < 4; i++) if (owner != -1 && g_own[i][0] == owner) player = i;
    struct held *h = &g_held[player];
    const double time = now();
    float dt = (float)(time - h->seen);
    const int fresh = !(dt >= 0.0f && dt < 0.25f) || dot(h->aim, ahead) < 0.7f; /* just switched on, or the view jumped */
    if (!(dt >= 0.0f && dt < 0.25f)) { h->helmet = h->spot = h->power = 0.0f; h->falling = 0; dt = 0.0f; }
    h->seen = time;
    float power = *(const float *)(light + 0xc8);
    power = power > 1.0f ? 1.0f : power > 0.0f ? power : 0.0f;
    if (power != h->power) h->falling = power < h->power;
    h->power = power;
    const int mode = g_mode[player];
    dim(h, owner, dt, !(h->spot > 0.004f)); /* at once while the light is off */
    h->helmet = fade(h->helmet, power, h->falling, mode & HELMET, dt);
    h->spot = fade(h->spot, power, h->falling, mode & GUN, dt);
    /* The helmet follows the eyes a moment late. */
    float aim[3], side[3];
    for (int i = 0; i < 3; i++) aim[i] = fresh ? ahead[i] : h->aim[i] + (ahead[i] - h->aim[i]) * (dt / (LAG + dt));
    if (!unit(aim)) for (int i = 0; i < 3; i++) aim[i] = ahead[i];
    const float along = dot(aim, ahead);
    if (along < LAG_COS) {
        for (int i = 0; i < 3; i++) side[i] = aim[i] - ahead[i] * along;
        if (unit(side)) for (int i = 0; i < 3; i++) aim[i] = ahead[i] * LAG_COS + side[i] * LAG_SIN;
    }
    for (int i = 0; i < 3; i++) h->aim[i] = aim[i];
    if (h->helmet > 0.004f) { add_cone(list, at, aim, &k_flood, scale * h->helmet); g_helmet_drawn++; }
    if (h->spot > 0.004f) {
        float place[3], way[3], where[3], out[3];
        point_spot(h, g_hand[player], reticle_drop(player), dt, place, way);
        for (int i = 0; i < 3; i++) {
            where[i] = at[i] + ahead[i] * place[0] + left[i] * place[1] + up[i] * place[2];
            out[i] = ahead[i] * way[0] + left[i] * way[1] + up[i] * way[2];
        }
        add_cone(list, where, out, &k_core, scale * h->spot * h->beam);
        add_cone(list, where, out, &k_spill, scale * h->spot * h->close);
        add_cone(list, where, out, &k_close, scale * h->spot * h->close);
        g_spot_drawn++;
    }
    return 1;
}
enum { SHOTGUN_KIND = 13 }; /* its kill type; the rifle has its own test */
static int has_light(u32 tag, const char *weapon)
{
    return weapon && (is_rifle(tag) || barrel_type(weapon) == SHOTGUN_KIND);
}
/* The flashlight button: a tap turns the helmet's light on or off, holding it the gun's, each without touching the other. A tap
 * counts when it is let go, so that holding does not touch the helmet. With no light on the gun in hand, holding is a tap too.
 * The game's own switch, which films and co-op share, turns over when the button goes down between one tick and the next.
 * It gets presses of our own, a tick long and a tick apart, only when the last light goes or the first comes.
 * `tick`: the game's time; u: the player's unit, or 0; `tag`, `weapon`: the tag of the gun in hand, or 0. */
#define HOLD_TIME 0.2
enum { TAPPED = 1, HELD };
static void light_button(u32 player, int tick, u32 *flags, int unit_index, const char *u, u32 tag, const char *weapon)
{
    static struct { double pressed, acted; int unit, down, done, mode, sent, pulse, pulse_tick; } state[4];
    if (!u || !g_value[FLASH]) { state[player].unit = 0; g_mode[player] = HELMET; return; }
    const double time = now();
    const int fitted = has_light(tag, weapon), actual = *(const u32 *)(u + 0x174) >> 27 & 1, down = *flags >> 2 & 1;
    int mode = state[player].mode, wanted = -1;
    if (state[player].unit != unit_index) { /* a new life, or a loaded save */
        memset(&state[player], 0, sizeof state[0]);
        state[player].unit = unit_index;
        state[player].sent = actual;
        state[player].down = down;
        state[player].done = 1;
        state[player].acted = -10.0;
        state[player].pulse_tick = tick;
        mode = actual ? HELMET : 0;
    }
    if (down && !state[player].down) {
        state[player].pressed = time;
        state[player].done = 0;
    } else if (down && !state[player].done && time - state[player].pressed >= HOLD_TIME) {
        wanted = mode ^ (fitted ? GUN : HELMET);
        g_presses = HELD;
    } else if (!down && state[player].down && !state[player].done) {
        wanted = mode ^ HELMET;
        g_presses = TAPPED;
    }
    state[player].down = down;
    if (!player) g_fitted = fitted;
    if (wanted >= 0) {
        mode = wanted;
        state[player].done = 1;
        state[player].acted = time;
    }
    /* the game's switch */
    *flags &= ~4u;
    if (state[player].pulse && tick != state[player].pulse_tick) { state[player].pulse = 0; state[player].pulse_tick = tick; } /* this tick without */
    if (!state[player].pulse && tick != state[player].pulse_tick && (mode != 0) != state[player].sent) {
        state[player].pulse = 1;
        state[player].pulse_tick = tick;
        state[player].sent = mode != 0;
    }
    if (state[player].pulse) *flags |= 4;
    else if (time - state[player].acted >= 1.0 && (mode != 0) == state[player].sent) { /* the game puts it out by itself too, in vehicles for one */
        state[player].sent = actual;
        if (!actual) mode = 0;
        else if (!mode) mode = HELMET;
    }
    state[player].mode = mode;
    g_mode[player] = fitted ? mode : mode & HELMET;
}
/* ---- the assault rifle's pause after its first bullet ----
 * Only this device's own trigger is touched, before the game reads it, so co-op, system link and films stay in step. */
__attribute__((visibility("hidden"))) void limit_fire(char *user, int time, u32 player)
{
    enum { UP, FIRST, PAUSE, AUTO };
    static struct { int phase, weapon, seen; } state[4];
    aim_style();
    if (player > 3) return;
    u32 *flags = (u32 *)(user + 4);
    int *phase = &state[player].phase;
    const int unit = *(int *)user;
    if (unit == -1) { for (int i = 0; i < 5; i++) g_own[player][i] = -1; *phase = UP; g_hand[player] = -1; light_button(player, time, flags, -1, 0, 0, 0); return; }
    const char *const *globals = ((const char *const *(*)(void *))(g_base + 0x122f41c))(g_base + 0x12d5f90);
    const char *headers = *globals ? *(const char *const *)(*globals + 0x48) : 0;
    const char *u = headers && *(const u32 *)(headers + (u64)(unit & 0xffff) * 16 + 12) ? object_memory(headers, unit) : 0;
    g_own[player][0] = unit;
    for (int i = 0; i < 4; i++) g_own[player][i + 1] = u ? *(const int *)(u + 0x260 + i * 4) : -1;
    const int slot = u ? *(const signed char *)(u + 0x25a) : -1, seat = u ? *(const short *)(u + 0x246) : -1;
    const int weapon = slot >= 0 && slot < 4 && seat == -1 ? *(const int *)(u + 0x260 + slot * 4) : -1;
    const u32 held_tag = weapon == -1 ? 0 : *(const unsigned short *)object_memory(headers, weapon);
    g_hand[player] = weapon;
    light_button(player, time, flags, unit, u, held_tag, weapon == -1 ? 0 : tag_get(held_tag));
    if (!(*flags & (1u << 18))) { *phase = UP; return; } /* trigger up */
    if (*phase == AUTO) return;
    if (!u || !g_value[TAP]) { *phase = AUTO; return; }
    if (weapon == -1) { *phase = AUTO; return; }
    const char *w = object_memory(headers, weapon);
    ensure_scanned();
    const u32 tag = *(const unsigned short *)w;
    if (!is_rifle(tag)) { *phase = AUTO; return; }
    const int fired = *(const int *)(w + 0x268);
    if (*phase == UP) { *phase = FIRST; state[player].weapon = weapon; state[player].seen = fired; }
    if (state[player].weapon != weapon) { *phase = AUTO; return; } /* swapped guns with the trigger held */
    if (*phase == FIRST && fired != state[player].seen) *phase = PAUSE;
    if (*phase != PAUSE) return;
    if (time < fired || time - fired >= TAP_TICKS) { *phase = AUTO; return; }
    *flags &= ~(1u << 18);
    *(float *)(user + 0x1c) = 0.0f;
}
extern void hook_cap(void), hook_loop(void), hook_tab(void), hook_fire(void), hook_mix(void), hook_simple(void);
static int original_count(int category) { return ((int (*)(int))ORIG(0))(category); }
static int hook_count(int category)
{
    int n = original_count(category);
    for (int i = 0; i < COUNT; i++) n += k_rows[i].page == category && category >= 0;
    return n;
}
static int own_row(int category, int index)
{
    if (category < 0) return -1;
    int at = index - original_count(category);
    for (int i = 0; at >= 0 && i < COUNT; i++) if (k_rows[i].page == category && at-- == 0) return i;
    return -1;
}
/* One step up or down. Lists wrap when `wrap`; returns whether the value changed. */
static int step_row(int r, int step, int wrap)
{
    int v = g_value[r] + (step < 0 ? -k_rows[r].step : k_rows[r].step);
    if (v < k_rows[r].low) v = wrap ? k_rows[r].high : k_rows[r].low;
    if (v > k_rows[r].high) v = wrap ? k_rows[r].low : k_rows[r].high;
    if (v == g_value[r]) return 0;
    g_value[r] = v;
    publish();
    save();
    return 1;
}
static int hook_read(int category, int index, int focused, int slot, int capturing, row_t *row)
{
    const int r = own_row(category, index);
    if (r < 0) return ((int (*)(int, int, int, int, int, row_t *))ORIG(1))(category, index, focused, slot, capturing, row);
    __builtin_memset(row, 0, sizeof *row);
    row->arg = 0x7000 + r;
    row->enabled = 1;
    put(row->text, sizeof row->text, k_rows[r].label);
    put(row->hint, sizeof row->hint, k_rows[r].about);
    if (r == FLASH) put(row->detail, sizeof row->detail, g_value[r] == 0 ? "Original" : "Realistic");
    else if (r == WEAPON) put(row->detail, sizeof row->detail, g_value[r] ? "Standard" : "Shrinks with FOV");
    else {
        put_int(row->detail, sizeof row->detail, r == GUNS ? g_value[r] / 100 : g_value[r]);
        put(row->detail, sizeof row->detail, r == FOV ? "" : r == GUNS ? "x" : "%");
    }
    if (r == FLASH && focused && g_value[r]) { 
        put(row->hint, sizeof row->hint, " Status: this gun "); put(row->hint, sizeof row->hint, g_fitted ? "has a light" : "has none");
        put(row->hint, sizeof row->hint, ", last press "); put(row->hint, sizeof row->hint, g_presses == TAPPED ? "tap" : g_presses == HELD ? "hold" : "none");
        put(row->hint, sizeof row->hint, ", helmet drawn "); put_int(row->hint, sizeof row->hint, g_helmet_drawn > 999999 ? 999999 : g_helmet_drawn);
        put(row->hint, sizeof row->hint, ", spot drawn "); put_int(row->hint, sizeof row->hint, g_spot_drawn > 999999 ? 999999 : g_spot_drawn);
        if (g_around >= 0) { put(row->hint, sizeof row->hint, ", light here "); put_int(row->hint, sizeof row->hint, g_around); }
        put(row->hint, sizeof row->hint, ", on gun "); put_int(row->hint, sizeof row->hint, g_spot_by_gun > 999999 ? 999999 : g_spot_by_gun);
    }
    if (r == GUNS && focused) {
        ensure_scanned();
        put(row->hint, sizeof row->hint, g_gun_count ? " This map: " : " This map (no list): ");
        put_int(row->hint, sizeof row->hint, g_boosted > 999999 ? 999999 : g_boosted);
        put(row->hint, sizeof row->hint, " of yours raised, ");
        put_int(row->hint, sizeof row->hint, g_left > 999999 ? 999999 : g_left);
        put(row->hint, sizeof row->hint, " others left alone.");
    }
    return 1;
}
static int hook_change(int category, int index, int step)
{
    const int r = own_row(category, index);
    if (r < 0) return ((int (*)(int, int, int))ORIG(2))(category, index, step);
    return step_row(r, step, r == WEAPON || r == FLASH);
}

/* ---- Halo's own Game Controls page: our rows after Controller Rumble ---- */
enum { OURS = 4, ID_TITLE = 0x72100010, ID_HINT = 0x72100020, ID_VALUE = 0x72100100 };
static const int k_ours[OURS] = { LEFT, RIGHT, TAP, AIM };
static int ours(int name) { return name >= ID_TITLE && name < ID_TITLE + OURS; }
enum { TAB_LEFT = 2, TAB_RIGHT = 4 };
enum { NAME = 0x29c, DESCRIPTION = 0x29e, DISPLAY_NAME = 0x10010, DISPLAY_GROUP = 0x10012, VALUE = 0x10a, ITEMS = 0x1010a };
typedef int (*string_id_fn)(void *, int, int, int *);
typedef int (*element_fn)(void *);
#define METHOD(object, offset, type) (*(type *)(*(char **)(object) + (offset)))
static void *g_original[5];

static int controls_count(void *data) { return ((element_fn)g_original[0])(data) + OURS; }
static int controls_string_id(void *data, int element, int column, int *out)
{
    const int extra = element - *(int *)((char *)data + 0x120); /* after the disc's own rows: rumble, ours, the rest */
    if (extra >= 1 && extra <= OURS) {
        const int group = *(int *)((char *)data + 0x124);
        if (column == NAME || column == DISPLAY_NAME) *out = ID_TITLE + extra - 1;
        else if (column == DESCRIPTION) *out = ID_HINT + extra - 1;
        else if (column == DISPLAY_GROUP && group != -1) *out = group;
        else return 0;
        return 1;
    }
    return ((string_id_fn)g_original[1])(data, extra > OURS ? element - OURS : element, column, out);
}
static int sidebar_string_id(void *data, int element, int column, int *out)
{
    if (element != -1 && column == VALUE) {
        void *base = *(void **)((char *)data + 0x10);
        int name = -1;
        if ((METHOD(base, 0x68, string_id_fn)(base, element, NAME, &name) & 1) && ours(name)) {
            *out = ID_VALUE + g_value[k_ours[name - ID_TITLE]] + (k_ours[name - ID_TITLE] == TAP ? 0x100 : k_ours[name - ID_TITLE] == AIM ? 0x200 : 0);
            return 1;
        }
    }
    return ((string_id_fn)g_original[2])(data, element, column, out);
}
static int controls_text(void *screen, int id, unsigned short *out)
{
    char value[12] = { 0 };
    const char *text = 0;
    if (ours(id)) text = k_rows[k_ours[id - ID_TITLE]].label;
    else if (id >= ID_HINT && id < ID_HINT + OURS) text = k_rows[k_ours[id - ID_HINT]].about;
    else if (id >= ID_VALUE && id <= ID_VALUE + 50) { put_int(value, sizeof value, id - ID_VALUE); put(value, sizeof value, "%"); text = value; }
    else if (id == ID_VALUE + 0x100 || id == ID_VALUE + 0x101) text = id & 1 ? "ON" : "OFF";
    else if (id == ID_VALUE + 0x200 || id == ID_VALUE + 0x201) text = id & 1 ? "HALO CE" : "HALO 3";
    if (!text) return ((int (*)(void *, int, unsigned short *))g_original[3])(screen, id, out);
    int i = 0;
    for (; text[i] && i < 1023; i++) out[i] = (u8)text[i];
    out[i] = 0;
    return 1;
}
static int controls_chosen(void *screen, const void *message, int list, void *item, void *data)
{
    int name = -1;
    if (list == ITEMS && data && (METHOD(data, 0x68, string_id_fn)(data, METHOD(item, 0x28, element_fn)(item), NAME, &name) & 1) &&
        ours(name)) {
        step_row(k_ours[name - ID_TITLE], 1, 1);
        return 1;
    }
    return ((int (*)(void *, const void *, int, void *, void *))g_original[4])(screen, message, list, item, data);
}
__attribute__((visibility("hidden"))) int tab_pressed(int name, int valid, int event)
{
    if (!(valid & 1) || !ours(name)) return 0;
    step_row(k_ours[name - ID_TITLE], event == TAB_RIGHT ? 1 : -1, k_ours[name - ID_TITLE] >= TAP);
    return 1;
}
/* ---- more rows on a page, and Exit Game in the main menu ----
 * A list has as many slots as its tag; the rest scrolls. The game adds one to its Settings list for Reset PC Defaults; this
 * is that routine, for any list and number. */
enum { ITEM = 5, LIST = 7, ROWS = 10, MENU_ROWS = 7, MAIN_MENU = 0x10080, CONTROLS_SCREEN = 0x10092, LEAVE_GAME = 0x106 };
typedef char *(*create_fn)(void *, const void *);
typedef void (*start_fn)(void *, const void *);
typedef const char *(*look_fn)(void *);
static void add_slots(char *list, int want)
{
    char *(*const sibling)(void *) = (char *(*)(void *))(g_base + 0x9c7b10); /* the widget a link leads to */
    if (!list) return;
    const int count = *(const int *)(list + 0x138), skin = *(const int *)(list + 0x130);
    const u32 rows = *(const u32 *)(list + 0x13c);
    int have = 0;
    for (char *w = sibling(list + 0x28); w; w = sibling(w + 0x40)) have += *(const int *)(w + 8) == ITEM;
    if (count < 2 || have != count || !rows || skin == -1) return;
    char *screen = ((char *(*)(void *))(g_base + 0x9c8e74))(list);
    const char *look = tag_get((u32)skin & 0xffff), *last = tag_memory(rows) + 0x30 * (count - 1);
    if (!screen || !look) return;
    for (int i = count; i < want; i++) {
        short row[0x18];
        for (int k = 0; k < 0x18; k++) row[k] = ((const short *)last)[k];
        for (int k = 6; k < 14; k += 4) { /* its place for wide and for square screens: top, left, bottom, right */
            const short pitch = (short)((row[k] - ((const short *)(last - 0x30))[k]) * (i - count + 1));
            row[k] += pitch;
            if (row[k + 2]) row[k + 2] += pitch;
        }
        char *item = METHOD(screen, 0xa8, create_fn)(screen, row);
        if (!item) return;
        ((void (*)(void *, void *))(g_base + 0x9caae8))(list, item);
        *(int *)(item + 0x130) = i;
        METHOD(item, 0x108, start_fn)(item, row);
        const char *core = METHOD(item, 0x48, look_fn)(item);
        ((void (*)(void *, const void *, int, int))(g_base + 0x9ca204))(item, look, *(const int *)(item + 0x128), *(const short *)(core + 0xc));
    }
}
static char *list_of(void *screen, int name) { return ((char *(*)(void *, int, int))(g_base + 0x9cf3a8))(screen, LIST, name); }
/* The help under the list starts where row 8 goes, so on this screen it moves down by the rows added. */
static int make_room(void) /* 0: it could not be moved, so there is no room for more rows */
{
    const int index = ((int (*)(int))(g_base + 0xac24bc))(CONTROLS_SCREEN);
    const char *screen = index == -1 ? 0 : tag_get((u32)index & 0xffff);
    if (!screen) return 0;
    int moved = 0;
    const int groups = *(const int *)(screen + 0x5c);
    const u32 at = *(const u32 *)(screen + 0x60);
    for (int i = 0; at && groups < 32 && i < groups; i++) {
        const char *group = tag_memory(at) + 0x6c * i;
        const u32 text = *(const u32 *)(group + 0x4c);
        if (*(const int *)(group + 0x48) != 1 || !text) continue;
        char *t = (char *)tag_memory(text);
        const int model = *(const int *)(t + 0xc);
        const char *base = model == -1 ? 0 : tag_get((u32)model & 0xffff);
        const short *from = base ? (const short *)(base + 0xc) : 0;
        short *place = (short *)(t + 0x1c);
        if (!from || from[0] != 262 || from[1] != 44) continue; /* not it */
        if (place[0] == from[0] + 25 * (ROWS - 7)) { moved = 1; continue; } /* done on an earlier visit */
        if (place[0] || place[1] || place[2] || place[3]) continue;
        /* the game keeps its map data read-only */
        if (mprotect((void *)((u64)place & ~0x3fffull), 0x4000, 3) || mprotect((void *)((u64)(place + 3) & ~0x3fffull), 0x4000, 3)) return 0;
        moved = 1;
        place[0] = from[0] + 25 * (ROWS - 7); place[1] = from[1]; place[2] = from[2]; place[3] = from[3];
    }
    return moved;
}
static void *g_menus[6];
static int g_room; /* the rows a settings page can show */
static void page_load(void *screen) { g_room = make_room() ? ROWS : 7; ((void (*)(void *))g_menus[0])(screen); }
static void page_setup(void *screen) { add_slots(list_of(screen, ITEMS), g_room); ((void (*)(void *))g_menus[1])(screen); }
static void controls_load(void *screen) { g_room = make_room() ? ROWS : 7; ((void (*)(void *))g_menus[2])(screen); }
static void controls_setup(void *screen) { add_slots(list_of(screen, ITEMS), g_room); ((void (*)(void *))g_menus[3])(screen); }
/* The main menu has a last entry for leaving, which the released game switches off; patch.py leaves it on. Choosing it fades
 * the menu out and notes the time; the Java side waits for that and closes the app. */
static void main_setup(void *screen) { add_slots(list_of(screen, MAIN_MENU), MENU_ROWS); ((void (*)(void *))g_menus[4])(screen); }
static int main_text(void *screen, int id, unsigned short *out)
{
    if (id != LEAVE_GAME) return ((int (*)(void *, int, unsigned short *))g_menus[5])(screen, id, out);
    const char *text = "EXIT GAME";
    for (int i = 0; ; i++) { out[i] = (u8)text[i]; if (!text[i]) return 1; }
}
__attribute__((visibility("default"))) u8 Java_io_github_summers_1aaron_halo3_Tuning_leaving(void **env, void *cls)
{
    static int ready;
    const int since = g_base ? *(const volatile int *)(g_base + 0x14bcc94) : 0;
    if (since == -1) ready = 1; /* the menus have started */
    return ready && since != -1 && since != 0;
}
static int extend_menus(void)
{
    static const struct { u32 slot, original; } k[6] = {
        { 0x1263680, 0xfe86d4 }, { 0x1263678, 0xfe8074 }, { 0x1252ac0, 0x9c27d0 }, { 0x1252ab8, 0xa8c374 },
        { 0x1251448, 0x9c3e08 }, { 0x1251428, 0x9c3ab8 } };
    void *const mine[6] = { page_load, page_setup, controls_load, controls_setup, main_setup, main_text };
    for (int i = 0; i < 6; i++) if (*(char **)(g_base + k[i].slot) != g_base + k[i].original &&
                                    *(void **)(g_base + k[i].slot) != mine[i]) return 0;
    if (mprotect(g_base + 0x1250000, 0x4000, 3) || mprotect(g_base + 0x1260000, 0x4000, 3)) return 0;
    for (int i = 0; i < 6; i++) { g_menus[i] = g_base + k[i].original; *(void *volatile *)(g_base + k[i].slot) = mine[i]; }
    mprotect(g_base + 0x1250000, 0x4000, 1);
    mprotect(g_base + 0x1260000, 0x4000, 1);
    return 1;
}
/* These functions are only reached through their classes' method tables, so the tables get ours instead. */
static int extend_controls(void)
{
    static const struct { u32 slot, original; } k[5] = {
        { 0x12503e8, 0xa90200 }, { 0x1250378, 0xa8fffc }, { 0x1250458, 0xa8b6bc }, { 0x1252a98, 0xa8cba0 }, { 0x1252af0, 0xa8d28c } };
    void *const mine[5] = { controls_count, controls_string_id, sidebar_string_id, controls_text, controls_chosen };
    for (int i = 0; i < 5; i++) if (*(char **)(g_base + k[i].slot) != g_base + k[i].original &&
                                    *(void **)(g_base + k[i].slot) != mine[i]) return 0;
    if (mprotect(g_base + 0x1250000, 0x4000, 3)) return 0;
    for (int i = 0; i < 5; i++) { g_original[i] = g_base + k[i].original; *(void *volatile *)(g_base + k[i].slot) = mine[i]; }
    mprotect(g_base + 0x1250000, 0x4000, 1);
    return 1;
}
static void *g_hooks[9];

static void copy_string(void **env, void *s, char *out, u64 cap)
{
    void **f = *(void ***)env;
    out[0] = 0;
    if (!s) return;
    const char *p = ((const char *(*)(void *, void *, u8 *))f[169])(env, s, 0); /* GetStringUTFChars */
    if (!p) return;
    put(out, cap, p);
    ((void (*)(void *, void *, const char *))f[170])(env, s, p);
}
__attribute__((visibility("default")))
int Java_io_github_summers_1aaron_halo3_Tuning_apply(void **env, void *cls, void *settings, void *maps,
    int left, int right, int fov, int weapon, int guns, int tap, int aim, int flash)
{
    const int in[COUNT] = { left, right, fov, weapon, guns, tap, aim, flash };
    void *h = dlopen("libhalo3.so", 2 | 4); /* RTLD_NOW | RTLD_NOLOAD */
    if (!h) return 1;
    char *entry = dlsym(h, "ANativeActivity_onCreate");
    if (!entry) return 2;
    g_base = entry - 0x11b3054;
    g_pad = (struct pad *)(g_base + 0x1362460);
    if (((u64)g_base & 0xfff) || g_pad->magic != 0x3b465a44u) return 3;
    copy_string(env, settings, g_file, sizeof g_file);
    copy_string(env, maps, g_maps, sizeof g_maps);
    for (int i = 0; i < COUNT; i++) {
        const int ok = in[i] >= k_rows[i].low && in[i] <= k_rows[i].high && (in[i] - k_rows[i].low) % k_rows[i].step == 0;
        g_value[i] = ok ? in[i] : k_rows[i].fallback;
    }
    publish();
    g_hooks[0] = hook_count; g_hooks[1] = hook_read; g_hooks[2] = hook_change; g_hooks[3] = hook_loop; g_hooks[4] = hook_cap; g_hooks[5] = hook_tab; g_hooks[6] = hook_fire; g_hooks[7] = hook_mix; g_hooks[8] = hook_simple;
    __atomic_store_n(&g_pad->hooks, (void *const *)g_hooks, __ATOMIC_RELEASE);
    if (!extend_menus()) __android_log_write(5, "Halo3Tuning", "Menu rows not added");
    if (!extend_controls()) { __android_log_write(5, "Halo3Tuning", "Game Controls rows not added"); return 4; }
    return 0;
}
