// Isochronous USB audio capture for the FLOW 8, bypassing Android's audio stack (which only passes 2 of its 10 channels).
// Java opens the device with UsbManager, claims the interfaces and selects the streaming alt setting;
// this file only queues isochronous IN transfers on the device's file descriptor (usbdevfs) and hands back the bytes.
#include <jni.h>
#include <linux/usbdevice_fs.h>
#include <sys/ioctl.h>
#include <errno.h>
#include <string.h>
#include <stdlib.h>
#include <stdint.h>

#define NURB 8      // transfers in flight
#define NPK 8       // packets per transfer (one per 1 ms frame on full speed)

typedef struct {
    int fd, ep, maxp;
    struct usbdevfs_urb *urb[NURB];
} Iso;

static struct usbdevfs_urb *mk(int ep, int maxp) {
    struct usbdevfs_urb *u = calloc(1, sizeof(*u) + NPK * sizeof(struct usbdevfs_iso_packet_desc));
    if (!u) return NULL;
    u->buffer = calloc(NPK, maxp);
    if (!u->buffer) { free(u); return NULL; }
    u->type = USBDEVFS_URB_TYPE_ISO;
    u->endpoint = ep;
    u->flags = USBDEVFS_URB_ISO_ASAP;
    u->buffer_length = NPK * maxp;
    u->number_of_packets = NPK;
    for (int i = 0; i < NPK; i++) u->iso_frame_desc[i].length = maxp;
    return u;
}

static void rearm(Iso *s, struct usbdevfs_urb *u) {
    u->status = 0; u->actual_length = 0; u->error_count = 0; u->start_frame = 0;
    u->flags = USBDEVFS_URB_ISO_ASAP; u->number_of_packets = NPK; u->buffer_length = NPK * s->maxp;
    for (int i = 0; i < NPK; i++) { u->iso_frame_desc[i].length = s->maxp; u->iso_frame_desc[i].actual_length = 0; u->iso_frame_desc[i].status = 0; }
}

static void freeAll(Iso *s) {
    for (int i = 0; i < NURB; i++) if (s->urb[i]) { free(s->urb[i]->buffer); free(s->urb[i]); }
    free(s);
}

JNIEXPORT jlong JNICALL Java_com_arkus1972_flow8control_UsbAudio_isoStart(JNIEnv *env, jclass c, jint fd, jint ep, jint maxp) {
    Iso *s = calloc(1, sizeof(Iso));
    if (!s) return -ENOMEM;
    s->fd = fd; s->ep = ep; s->maxp = maxp;
    for (int i = 0; i < NURB; i++) {
        s->urb[i] = mk(ep, maxp);
        if (!s->urb[i]) { freeAll(s); return -ENOMEM; }
    }
    for (int i = 0; i < NURB; i++) {
        if (ioctl(fd, USBDEVFS_SUBMITURB, s->urb[i]) < 0) {
            int e = errno;
            for (int k = 0; k < i; k++) ioctl(fd, USBDEVFS_DISCARDURB, s->urb[k]);
            void *p; for (int k = 0; k < i; k++) ioctl(fd, USBDEVFS_REAPURB, &p);
            freeAll(s);
            return -(jlong) e;
        }
    }
    return (jlong) (intptr_t) s;
}

// waits for one finished transfer, copies the received bytes (packets back to back) into out, queues it again
JNIEXPORT jint JNICALL Java_com_arkus1972_flow8control_UsbAudio_isoRead(JNIEnv *env, jclass c, jlong h, jbyteArray out) {
    Iso *s = (Iso *) (intptr_t) h;
    struct usbdevfs_urb *u = NULL;
    if (ioctl(s->fd, USBDEVFS_REAPURB, &u) < 0 || !u) return -errno;
    jsize cap = (*env)->GetArrayLength(env, out);
    jint n = 0;
    unsigned char *buf = (unsigned char *) u->buffer;
    for (int i = 0; i < u->number_of_packets; i++) {
        int len = u->iso_frame_desc[i].actual_length;
        if (u->iso_frame_desc[i].status != 0 || len <= 0) continue;
        if (n + len > cap) len = cap - n;
        if (len <= 0) break;
        (*env)->SetByteArrayRegion(env, out, n, len, (const jbyte *) (buf + i * s->maxp));
        n += len;
    }
    rearm(s, u);
    if (ioctl(s->fd, USBDEVFS_SUBMITURB, u) < 0) return -errno;
    return n;
}

JNIEXPORT void JNICALL Java_com_arkus1972_flow8control_UsbAudio_isoStop(JNIEnv *env, jclass c, jlong h) {
    Iso *s = (Iso *) (intptr_t) h;
    if (!s) return;
    for (int i = 0; i < NURB; i++) ioctl(s->fd, USBDEVFS_DISCARDURB, s->urb[i]);
    for (int i = 0; i < NURB; i++) { void *p; if (ioctl(s->fd, USBDEVFS_REAPURB, &p) < 0) break; }
    freeAll(s);
}
