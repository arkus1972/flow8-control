package com.arkus1972.flow8control;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.hardware.usb.UsbConstants;
import android.hardware.usb.UsbDevice;
import android.hardware.usb.UsbDeviceConnection;
import android.hardware.usb.UsbInterface;
import android.hardware.usb.UsbManager;
import android.os.Build;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * Direct USB audio capture: Android's audio stack opens the FLOW 8 as stereo only, so for all 10 channels the app
 * claims the mixer's USB audio interfaces itself (the kernel driver lets go of them meanwhile), picks the
 * streaming alt setting and reads the isochronous IN endpoint through flowusb.c.
 */
class UsbAudio {
    static boolean libOk;
    static String libErr = "";
    static {
        try { System.loadLibrary("flowusb"); libOk = true; } catch (Throwable t) { libErr = String.valueOf(t.getMessage()); }
    }
    static native long isoStart(int fd, int ep, int maxPacket);
    static native int isoRead(long h, byte[] out);
    static native void isoStop(long h);

    static final String ACTION = "com.arkus1972.flow8control.USB_PERMISSION";

    /** what the device descriptors say about the capture stream */
    static final class Desc {
        int acIf = -1, asIf = -1, alt = -1, ep = -1, maxp = 0, ch = 0, subslot = 0, bits = 0, clock = -1, terminal = -1;
        JSONObject json() throws JSONException {
            JSONObject o = new JSONObject();
            o.put("acIf", acIf); o.put("asIf", asIf); o.put("alt", alt); o.put("ep", ep); o.put("maxp", maxp);
            o.put("ch", ch); o.put("subslot", subslot); o.put("bits", bits); o.put("clock", clock);
            return o;
        }
    }

    static UsbDevice find(UsbManager um) {
        UsbDevice best = null;
        for (UsbDevice d : um.getDeviceList().values()) {
            boolean audio = false;
            for (int i = 0; i < d.getInterfaceCount(); i++) if (d.getInterface(i).getInterfaceClass() == UsbConstants.USB_CLASS_AUDIO) audio = true;
            if (!audio) continue;
            if (d.getVendorId() == 0x1397) return d;                 // Behringer / Music Tribe
            if (best == null) best = d;
        }
        return best;
    }

    interface Done { void ok(UsbDevice d); void fail(String why); }

    /** asks Android for access to the mixer's USB port (a system dialog the first time) */
    static void permission(Context ctx, Done done) {
        UsbManager um = (UsbManager) ctx.getSystemService(Context.USB_SERVICE);
        UsbDevice d = um == null ? null : find(um);
        if (d == null) { done.fail("Nie widzę FLOW 8 na USB"); return; }
        if (um.hasPermission(d)) { done.ok(d); return; }
        final Context app = ctx.getApplicationContext();
        BroadcastReceiver r = new BroadcastReceiver() {
            @Override public void onReceive(Context c, Intent it) {
                try { app.unregisterReceiver(this); } catch (Exception ignored) {}
                if (it.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false) || um.hasPermission(d)) done.ok(d);
                else done.fail("Brak zgody na dostęp do FLOW 8 przez USB");
            }
        };
        IntentFilter f = new IntentFilter(ACTION);
        if (Build.VERSION.SDK_INT >= 33) app.registerReceiver(r, f, Context.RECEIVER_NOT_EXPORTED);
        else app.registerReceiver(r, f);
        Intent it = new Intent(ACTION).setPackage(app.getPackageName());
        int fl = Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0;
        um.requestPermission(d, PendingIntent.getBroadcast(app, 0, it, fl | PendingIntent.FLAG_UPDATE_CURRENT));
    }

    /** walks the raw configuration descriptor (USB Audio Class 2) and finds the capture stream */
    static Desc parse(byte[] raw) {
        Desc d = new Desc();
        int curIf = -1, curAlt = -1, curClass = -1, curSub = -1;
        int bestCh = 0;
        java.util.HashMap<Integer, Integer> otClock = new java.util.HashMap<>();
        int linkOfAlt = -1, chOfAlt = 0, subOfAlt = 0, bitsOfAlt = 0;
        for (int p = 0; p + 2 <= raw.length; ) {
            int len = raw[p] & 0xff, type = raw[p + 1] & 0xff;
            if (len < 2 || p + len > raw.length) break;
            if (type == 0x04 && len >= 9) {                          // interface
                curIf = raw[p + 2] & 0xff; curAlt = raw[p + 3] & 0xff; curClass = raw[p + 5] & 0xff; curSub = raw[p + 6] & 0xff;
                if (curClass == 1 && curSub == 1 && d.acIf < 0) d.acIf = curIf;
                linkOfAlt = -1; chOfAlt = 0; subOfAlt = 0; bitsOfAlt = 0;
            } else if (type == 0x24 && curClass == 1 && curSub == 1 && len >= 3) {    // audio control, class specific
                int st = raw[p + 2] & 0xff;
                if (st == 0x03 && len >= 9) otClock.put(raw[p + 3] & 0xff, raw[p + 8] & 0xff);   // output terminal -> its clock
                if (st == 0x0A && len >= 4 && d.clock < 0) d.clock = raw[p + 3] & 0xff;            // first clock source
            } else if (type == 0x24 && curClass == 1 && curSub == 2 && len >= 3) {    // audio streaming, class specific
                int st = raw[p + 2] & 0xff;
                if (st == 0x01 && len >= 11) { linkOfAlt = raw[p + 3] & 0xff; chOfAlt = raw[p + 10] & 0xff; }
                if (st == 0x02 && len >= 6) { subOfAlt = raw[p + 4] & 0xff; bitsOfAlt = raw[p + 5] & 0xff; }
            } else if (type == 0x05 && len >= 7 && curClass == 1 && curSub == 2) {    // endpoint in a streaming alt
                int addr = raw[p + 2] & 0xff, attr = raw[p + 3] & 0xff, mp = ((raw[p + 4] & 0xff) | (raw[p + 5] & 0xff) << 8) & 0x7ff;
                if ((addr & 0x80) != 0 && (attr & 3) == 1 && chOfAlt > 0 && (attr & 0x30) != 0x10 && chOfAlt >= bestCh) {
                    bestCh = chOfAlt;
                    d.asIf = curIf; d.alt = curAlt; d.ep = addr; d.maxp = mp; d.ch = chOfAlt; d.subslot = subOfAlt; d.bits = bitsOfAlt; d.terminal = linkOfAlt;
                }
            }
            p += len;
        }
        if (d.terminal >= 0 && otClock.containsKey(d.terminal)) d.clock = otClock.get(d.terminal);
        return d;
    }

    // ---------------------------------------------------------------- an open capture
    final UsbDeviceConnection conn;
    final Desc desc;
    final UsbInterface ac, asAlt, asZero;
    long handle;
    int rate = 48000;
    String rateNote = "";

    private UsbAudio(UsbDeviceConnection c, Desc d, UsbInterface ac, UsbInterface alt, UsbInterface zero) {
        conn = c; desc = d; this.ac = ac; asAlt = alt; asZero = zero;
    }

    static UsbAudio open(Context ctx, UsbDevice dev, int wantRate) throws Exception {
        if (!libOk) throw new Exception("Brak modułu USB (" + libErr + ")");
        UsbManager um = (UsbManager) ctx.getSystemService(Context.USB_SERVICE);
        UsbDeviceConnection c = um.openDevice(dev);
        if (c == null) throw new Exception("Android nie otworzył portu USB miksera");
        try {
            Desc d = parse(c.getRawDescriptors());
            if (d.asIf < 0 || d.ch <= 0 || d.subslot <= 0) throw new Exception("Nie rozpoznaję strumienia nagrywania w opisie USB");
            UsbInterface ac = null, alt = null, zero = null;
            for (int i = 0; i < dev.getInterfaceCount(); i++) {
                UsbInterface it = dev.getInterface(i);
                if (it.getId() == d.acIf && it.getAlternateSetting() == 0) ac = it;
                if (it.getId() == d.asIf && it.getAlternateSetting() == d.alt) alt = it;
                if (it.getId() == d.asIf && it.getAlternateSetting() == 0) zero = it;
            }
            if (alt == null) throw new Exception("Brak interfejsu nagrywania");
            if (ac != null && !c.claimInterface(ac, true)) throw new Exception("Nie mogę przejąć sterowania USB miksera");
            if (!c.claimInterface(alt, true)) throw new Exception("Nie mogę przejąć wejścia USB miksera");
            UsbAudio u = new UsbAudio(c, d, ac, alt, zero);
            if (zero != null) c.setInterface(zero);
            // UAC2 clock: SET CUR sampling frequency, then read it back
            if (d.clock >= 0 && d.acIf >= 0) {
                byte[] f = { (byte) wantRate, (byte) (wantRate >> 8), (byte) (wantRate >> 16), (byte) (wantRate >> 24) };
                int w = c.controlTransfer(0x21, 0x01, 0x0100, (d.clock << 8) | d.acIf, f, 4, 1000);
                byte[] g = new byte[4];
                int r = c.controlTransfer(0xA1, 0x01, 0x0100, (d.clock << 8) | d.acIf, g, 4, 1000);
                if (r == 4) { int got = (g[0] & 0xff) | (g[1] & 0xff) << 8 | (g[2] & 0xff) << 16 | (g[3] & 0xff) << 24; if (got > 0) u.rate = got; }
                u.rateNote = "set " + w + " get " + r;
            }
            if (!c.setInterface(alt)) throw new Exception("Mikser nie włączył strumienia USB");
            long h = isoStart(c.getFileDescriptor(), d.ep, d.maxp);
            // the handle is a native pointer: on arm64 Android it carries a tag in the top byte, so it can look negative.
            // Only 0 and -1..-4095 (minus errno) are errors.
            if (h == 0 || (h < 0 && h > -4096)) throw new Exception("Nie mogę czytać z USB (błąd " + (-h) + ")");
            u.handle = h;
            return u;
        } catch (Exception x) {
            try { c.close(); } catch (Exception ignored) {}
            throw x;
        }
    }

    /** bytes of interleaved frames, or a negative error */
    int read(byte[] out) { return isoRead(handle, out); }

    void close() {
        if (handle != 0) { try { isoStop(handle); } catch (Throwable ignored) {} handle = 0; }
        try { if (asZero != null) conn.setInterface(asZero); } catch (Exception ignored) {}
        try { conn.releaseInterface(asAlt); } catch (Exception ignored) {}
        try { if (ac != null) conn.releaseInterface(ac); } catch (Exception ignored) {}
        try { conn.close(); } catch (Exception ignored) {}
    }

    /** sample at frame i, channel c of a block, as -1..1 */
    static double sample(byte[] b, int frame, int c, int ch, int sub) {
        int p = (frame * ch + c) * sub;
        switch (sub) {
            case 2: return (short) ((b[p] & 0xff) | b[p + 1] << 8) / 32768.0;
            case 3: return ((b[p] & 0xff) | (b[p + 1] & 0xff) << 8 | b[p + 2] << 16) / 8388608.0;
            default: return ((b[p] & 0xff) | (b[p + 1] & 0xff) << 8 | (b[p + 2] & 0xff) << 16 | b[p + 3] << 24) / 2147483648.0;
        }
    }
}
