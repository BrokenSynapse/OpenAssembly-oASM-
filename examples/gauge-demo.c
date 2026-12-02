#include "peripheral.h"
#include <stdbool.h>
#include <string.h>

extern void cerberus_print(const char *);
enum { ADDRESS = 64, DURATION = 200, INTERVAL = 4 };
static unsigned char reply[32768];
static unsigned cursor, length;

typedef struct { const char *text; uint64_t number; } Arg;
#define TEXT(s) ((Arg){.text = (s)})
#define INTEGER(n) ((Arg){.number = (n)})

static unsigned take(void) { return cursor < length ? reply[cursor++] : 256; }

static bool size16(unsigned *out) {
    unsigned hi = take(), lo = take();
    if (hi > 255 || lo > 255) return false;
    *out = hi * 256 + lo;
    return true;
}

static bool read_text(char *out, unsigned capacity) {
    unsigned size;
    if (take() != 5 || !size16(&size) || size >= capacity || size > length - cursor) return false;
    memcpy(out, reply + cursor, size);
    out[size] = 0;
    cursor += size;
    return true;
}

static bool read_integer(uint64_t *out) {
    if (take() != 3 || length - cursor < 8) return false;
    *out = 0;
    for (unsigned i = 0; i < 8; i++) *out = (*out << 8) | take();
    return true;
}

static unsigned write_text(unsigned char *out, const char *text) {
    unsigned size = (unsigned)strlen(text);
    out[0] = (unsigned char)(size >> 8);
    out[1] = (unsigned char)size;
    memcpy(out + 2, text, size);
    return size + 2;
}

static bool exchange(const unsigned char *packet, unsigned size) {
    length = ioc_peripheral_submit(packet, size);
    cursor = 0;
    if (length < 2) return false;
    ioc_peripheral_read(reply, length);
    return take() == 1;
}

static bool call(const char *address, const char *method, unsigned argc, const Arg *args) {
    unsigned char packet[256] = {2};
    unsigned size = 1;
    size += write_text(packet + size, address);
    size += write_text(packet + size, method);
    packet[size++] = (unsigned char)argc;
    for (unsigned i = 0; i < argc; i++) {
        if (args[i].text) {
            packet[size++] = 5;
            size += write_text(packet + size, args[i].text);
        } else {
            packet[size++] = 3;
            for (int shift = 56; shift >= 0; shift -= 8)
                packet[size++] = (unsigned char)(args[i].number >> shift);
        }
    }
    if (exchange(packet, size)) return true;
    cerberus_print("Gauge demo: ");
    cerberus_print(method);
    unsigned size_error;
    if (length >= 3 && reply[0] == 0 && size16(&size_error) && size_error <= length - cursor) {
        char error[192];
        if (size_error >= sizeof(error)) size_error = sizeof(error) - 1;
        memcpy(error, reply + cursor, size_error);
        error[size_error] = 0;
        cerberus_print(": ");
        cerberus_print(error);
    }
    cerberus_print("\n");
    return false;
}

#define CALL(a, m, ...) call((a), (m), sizeof((Arg[]){__VA_ARGS__}) / sizeof(Arg), (Arg[]){__VA_ARGS__})

static bool discover(char panel[ADDRESS], char dial[ADDRESS], char bar[ADDRESS]) {
    unsigned char list = 0;
    unsigned entries;
    if (!exchange(&list, 1) || take() != 1 || take() != 6 || !size16(&entries)) return false;
    for (unsigned i = 0; i < entries; i++) {
        char address[128], kind[128];
        if (!read_text(address, sizeof(address)) || !read_text(kind, sizeof(kind))) return false;
        char *target = !strcmp(kind, "panel_io") ? panel : !strcmp(kind, "analog_gauge") ? dial
                     : !strcmp(kind, "bar_gauge") ? bar : NULL;
        if (!target) continue;
        if (*target) {
            cerberus_print("More than one ");
            cerberus_print(kind);
            cerberus_print(" is visible. Leave one device of that type on this PC's bus.\n");
            return false;
        }
        if (strlen(address) >= ADDRESS) return false;
        strcpy(target, address);
    }
    if (!*dial) cerberus_print("No analog_gauge found on the peripheral chain.\n");
    if (!*bar) cerberus_print("No bar_gauge found on the peripheral chain.\n");
    return *dial && *bar;
}

static void print_number(uint64_t value) {
    char digits[21];
    unsigned i = sizeof(digits) - 1;
    digits[i] = 0;
    do { digits[--i] = (char)('0' + value % 10); value /= 10; } while (value);
    cerberus_print(digits + i);
}

static bool layout(const char *address, bool dial) {
    unsigned pairs;
    if (!call(address, "getLayout", 0, NULL) || take() != 1 || take() != 6 || !size16(&pairs)) return false;
    uint64_t width = 0, height = 0;
    for (unsigned i = 0; i < pairs; i++) {
        char key[32];
        uint64_t value;
        if (!read_text(key, sizeof(key)) || !read_integer(&value)) return false;
        if (!strcmp(key, "width")) width = value;
        if (!strcmp(key, "height")) height = value;
    }
    bool valid = dial ? width == height && width >= 2 && width <= 3 : width >= 2 && height == 1;
    if (!valid) {
        cerberus_print(dial ? "Analog dial reports " : "Bar gauge reports ");
        print_number(width);
        cerberus_print("x");
        print_number(height);
        cerberus_print(dial ? ". Expected a same-facing 2x2 or 3x3 dial.\n"
                            : ". Expected a same-facing horizontal run of 2+ bars.\n");
    }
    return valid;
}

static bool slider(const char *panel, uint64_t *target) {
    return CALL(panel, "getControl", TEXT("slider"), INTEGER(1))
        && take() == 1 && read_integer(target) && *target <= 15;
}

static void wait_until(uint64_t deadline) {
    while (ioc_powered_ticks() < deadline) ioc_request(8, 20, 0, 0);
}

static int stop_with_error(void) {
    cerberus_print("Gauge demo stopped. This window will close in 6 game seconds.\n");
    wait_until(ioc_powered_ticks() + 120);
    return 1;
}

int industrial_main(void) {
    char panel[ADDRESS] = {0}, dial[ADDRESS] = {0}, bar[ADDRESS] = {0};
    if (!discover(panel, dial, bar) || !layout(dial, true) || !layout(bar, false)) {
        return stop_with_error();
    }
    uint64_t target = 15;
    bool use_slider = *panel != 0;
    if (!use_slider) cerberus_print("No slider panel found. Running a full 0-100% sweep.\n");
    if (use_slider && !slider(panel, &target)) {
        cerberus_print("The panel needs slider 1. Use a Slider Panel or a mixed Control Panel.\n");
        return stop_with_error();
    }
    if ((use_slider && !CALL(panel, "setControlLabel", TEXT("slider"), INTEGER(1), TEXT("Gauge level")))
            || !CALL(dial, "setAngles", INTEGER(310), INTEGER(50))
            || !CALL(dial, "setNeedleColor", INTEGER(0xFFAA44))
            || !CALL(bar, "setBarColor", INTEGER(0x45E6A7))
            || !CALL(dial, "setTextColor", INTEGER(0xF0F5FF))
            || !CALL(bar, "setTextColor", INTEGER(0xF0F5FF))
            || !CALL(dial, "setTickColor", INTEGER(0x69B8FF))
            || !CALL(bar, "setTickColor", INTEGER(0x69B8FF))
            || !CALL(dial, "setLabel", TEXT("Slider level"), TEXT("%"))
            || !CALL(bar, "setLabel", TEXT("Slider level"), TEXT("%"))) return stop_with_error();

    bool ok = CALL(dial, "setReading", INTEGER(0), INTEGER(100), INTEGER(0))
           && CALL(bar, "setReading", INTEGER(0), INTEGER(100), INTEGER(0));
    if (ok) cerberus_print(use_slider ? "Sweeping for 10 game seconds. Slider 1 sets the target.\n"
                                     : "Sweeping for 10 game seconds.\n");
    uint64_t start = ioc_powered_ticks();
    int last = 0;
    while (ok) {
        uint64_t elapsed = ioc_powered_ticks() - start;
        if (elapsed > DURATION) elapsed = DURATION;
        if (use_slider && !slider(panel, &target)) { ok = false; break; }
        int level = (int)((100 * target * elapsed + 15 * DURATION / 2) / (15 * DURATION));
        if (level != last) {
            ok = CALL(dial, "setValue", INTEGER(level)) && CALL(bar, "setValue", INTEGER(level));
            last = level;
        }
        if (elapsed == DURATION) break;
        uint64_t next = elapsed + INTERVAL;
        wait_until(start + (next < DURATION ? next : DURATION));
    }
    if (ok) wait_until(ioc_powered_ticks() + 4);
    bool dial_reset = CALL(dial, "setValue", INTEGER(0));
    bool bar_reset = CALL(bar, "setValue", INTEGER(0));
    if (dial_reset && bar_reset) cerberus_print("Both gauges reset to zero.\n");
    return ok && dial_reset && bar_reset ? 0 : stop_with_error();
}
