# FLOW 8 Control

An alternative Android app for the Behringer FLOW 8, with 10-track USB recording.

I own a Behringer FLOW 8 and play live with it. I wanted more out of my phone than FLOW Mix gives me, so I built my own Android app. It controls the mixer over Bluetooth, just like FLOW Mix, but it is designed for use on stage. It also has a few things the factory app doesn't have at all, such as **multitrack recording of every channel over USB**.

This is a hobby project. It is not affiliated with Behringer / Music Tribe in any way.

---

## The mixer on your phone

<img src="docs/screenshots/01-all-channels-landscape.png" alt="all channels landscape" width="720">

Turn the phone sideways and you get all eight strips at once: gain knobs, faders, mute, solo and pan. The bus switch at the bottom flips everything between main, mon 1, mon 2, fx 1 and fx 2. The display on top shows live meters and the exact values of the channel you touched last.

<img src="docs/screenshots/02-channel-portrait.png" alt="channel portrait" width="320">

Held upright, you get one channel per screen with a big fader and a big gain knob. Swipe sideways to move to the next channel. This is the view I use most on stage.

- **Two-way sync.** Move a fader on the mixer and the app follows. Move it in the app and the mixer follows. The app reads the whole mixer state when it connects.
- **Real values.** Faders use the mixer's own 255-step law and show dB in 0.5 dB steps, exactly as the mixer does. You can tap any value to type it in.
- **Built for fingers on stage.** A fader only moves when you grab its cap. It never jumps to where you touched. There is an adjustable 0 dB "detent" you can feel, plus optional drag resistance, click sounds and vibration on the knobs.
- **Channel names and colours.** Names come from the mixer, and if you rename a channel in the app, the new name is sent back to the mixer. Each fader and knob can have its own colour.

## Everything for one channel in one place

<img src="docs/screenshots/03-channel-page.png" alt="channel page" width="320">

Hold a fader to open its channel page. It shows the sends to main, both monitors and both effects, the 4-band EQ, the low cut, the compressor (with a gain-reduction indicator), 48 V and phase. You can also lock a channel so it can't be changed by accident.

<img src="docs/screenshots/04-eq-editor.png" alt="eq editor" width="320">

The EQ editor draws the curve and lets you set frequency, gain and Q for each band. Holding a master fader on main or a monitor opens the 9-band output EQ.

<img src="docs/screenshots/05-effects.png" alt="effects" width="320">

Both effect engines are on one page: program, parameters, send and return.

## Meters view

<img src="docs/screenshots/06-meters-view.png" alt="meters view" width="720">

This view shows big 30-segment meters with peak hold. Drag a finger up or down on a column to change that channel's level without leaving the meters.

## Mixer settings, scenes and channel presets

<img src="docs/screenshots/07-mixer-settings.png" alt="mixer settings" width="320">

The app gives you the mixer's deeper settings in one place:
- output limiters, with a warning when a threshold is set very low
- +4 dBu / -10 dBV output levels
- monitor pre/post and stereo link
- headphone source
- USB mode and USB routing
- FX tempo and the foot switch function

Scenes can be loaded, saved, renamed and deleted. There are also **channel presets**: save the low cut + EQ + compressor of one channel and load all or part of it onto another. Presets can be backed up to a file.

## Setlists with MIDI control

<img src="docs/screenshots/08-setlist.png" alt="setlist" width="320">

A song in a setlist stores the tempo, both effect programs with their settings and, optionally, a mixer scene. You switch songs with the big previous/next buttons, a MIDI controller (USB or Bluetooth MIDI: notes, CC or program change, with "learn") or a Bluetooth page turner. That works even while the screen is locked.

The built-in **metronome** keeps the FLOW 8's FX tempo in sync. Its click can go to the left channel only, the right channel only or both. Cable the phone into two mixer inputs and you can send the click to the monitors and keep it out of the PA.

## 10-track recorder over USB

<img src="docs/screenshots/09-recorder.png" alt="recorder" width="320">

This is my favourite part. In USB "recording" mode the FLOW 8 sends 10 channels to the computer. Android only opens it as a stereo device, so the app reads the USB audio stream directly and records **every channel to its own WAV file** (48 kHz, 24-bit). I've tested this on my phone with my own mixer, and every channel really does land on its own track.

<img src="docs/screenshots/10-player-landscape.png" alt="player landscape" width="720">

After the gig you mix the recording on the phone. Every track has its own fader, pan knob, mute and solo, and stereo pairs can be joined or split. You can loop a section, play back through the phone or **back into the mixer over USB**, export a stereo mix to WAV, or share the raw tracks for a proper mix in a DAW.

## Also in the app

- A measuring tool that logs every meter frame for 10 minutes and shows *where* a level drop came from: the input, the limiter or the compressor. It helped me track down random dropouts on my own mixer (a factory reset fixed them in the end).
- A screen lock for gigs.
- Light and dark themes.
- Polish and English.

<img src="docs/screenshots/11-app-settings.png" alt="app settings" width="320">

---

## Status

- **Tested on my FLOW 8:** faders, gain, mute, solo, pan, meters, reading the mixer state, channel names, limiter readout, and the 10-track recording and playback.
- **Not confirmed on the mixer yet:** EQ, effects, scenes and some of the settings. These are based on how the factory app talks to the mixer.
- **Platform:** Android only (tested on a Xiaomi phone). Bluetooth control needs no cables. Recording needs a USB cable from the phone (USB-C / OTG) to the mixer.

Feedback and bug reports are very welcome (open an issue), especially on the parts I haven't been able to confirm yet.

**Download:** [flow8-control.apk](https://github.com/arkus1972/flow8-control/releases/download/android/flow8-control.apk) (latest build). Install it on the phone and allow installing from this source when Android asks.
