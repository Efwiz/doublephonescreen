# DoublePhoneScreen

Turn two Android phones into one tall desktop-style browser surface. One phone hosts a single full-height WebView; the second displays the other half over a local TCP connection.

## Requirements

- Android 8.0 (API 26) or newer on both devices.
- Landscape orientation on both devices.
- The same local network, or a USB-tethering link that exposes the phones to one another.
- A mouse/keyboard connected to the server phone is optional.

## Build

Every push to `main` starts the **Build debug APK** GitHub Actions workflow.

1. Open the repository's **Actions** tab.
2. Select the latest **Build debug APK** run.
3. Open the **Build** job and download the `doublephonescreen-debug` artifact.
4. Extract the ZIP and install `app-debug.apk` on both phones.

You can also build locally with Android Studio (JDK 17, Android SDK 35):

```bash
gradle :app:assembleDebug
```

The app targets Android 14 (API 34), compiles against API 35, and supports Android 8.0+ (API 26).

## Connect the phones

### Option A — same Wi-Fi / hotspot

1. Connect both phones to the same Wi-Fi network. Alternatively, enable the hotspot on one phone and connect the other to it.
2. Open DoublePhoneScreen on the phone that will host the browser and tap **Я основной телефон — Сервер**.
3. Open the app on the second phone and tap **Я второй экран — Клиент**.
4. On the client, tap **Автопоиск**. If discovery does not find the server, enter the IP shown on the server screen and tap **Подключиться**.

### Option B — USB tethering

USB tethering between two Android phones depends on USB host/device roles, cable support, and manufacturer firmware; it is not available on every phone pair.

1. Connect the phones with a data-capable USB cable/OTG adapter that supports the required host/device roles.
2. Enable **USB-модем** on the phone that provides the network connection, if Android offers that option for the connected device.
3. Check that the phones receive addresses on the same subnet. The server prefers to display an address in `192.168.42.x` when available.
4. If USB tethering is not offered or the phones cannot reach each other, use the same Wi-Fi network or a hotspot instead.

The app listens on TCP port **8888**. Both devices must be able to communicate on that port; guest Wi-Fi networks and some tethering implementations isolate connected clients.

## Use

1. On the server, select whether the client phone is **СНИЗУ** (default) or **СВЕРХУ**.
2. Start the server role, then connect from the client.
3. The server opens one WebView whose logical height is twice the server display height. Both halves are slices of this same WebView and therefore share one browser scroll position.
4. Touch scrolling from the client is forwarded as one ordered gesture stream. The client queues input events in order, and the server preserves the original touch down-time so Chromium sees a continuous swipe.
5. The server captures the remote half as JPEG frames (up to 25 FPS, scaled to a maximum width of 1280 px).
6. Use the small floating browser button on the server to open the address/navigation controls.

### Mouse

- Move the mouse to the seam between the two phones. The app requests Android pointer capture when the pointer reaches the edge that leads to the client screen.
- While captured, the server tracks relative mouse movement across the virtual two-screen canvas. A custom pointer remains visible on the server half and is mirrored on the client half.
- Left/right/middle button presses and the scroll wheel are forwarded to the same WebView. Ctrl + wheel keeps its modifier state.
- Press **Esc** to release pointer capture and return to the normal Android mouse pointer.

Both halves always display the same WebView document; the app does not create two browser tabs or two independently scrolling pages.

## Important limitations

- This is a no-root prototype built on Android WebView and TCP sockets, not a system-level virtual display. It does not merge the Android displays for other apps.
- WebView rendering of very tall pages, WebGL, video, protected content, and off-screen drawing varies by device and site. Heavy Figma documents may exceed the phones' CPU/GPU or memory budgets.
- Google sign-in and some identity providers block embedded WebViews by policy. A desktop User-Agent does not override those provider restrictions.
- Android does not guarantee that a USB-tethered phone pair will share a routable subnet. Wi-Fi/hotspot is the fallback.
- Mouse pointer capture is supported on Android 8.0+ but behavior depends on the connected mouse and firmware. The app forwards common pointer, wheel, touch, and key events; it is not a complete replacement for a PC browser input stack.
- The JPEG stream is unencrypted and intended for a trusted local network. Do not expose TCP port 8888 to the internet or an untrusted network.

## Updating

Install the APK from the **same Actions run on both phones**. The client and server use the same TCP input protocol and must run the same app version. If Android refuses an update because the debug signing key changed between workflow runs, uninstall the previous debug build first, then install the new APK on both devices.

## Project structure

- `browser/` — desktop-style WebView configuration.
- `input/` — virtual cursor routing and remote input dispatch.
- `network/` — TCP frame/control protocol, address detection, and discovery.
- `stream/` — off-screen WebView half capture.
- `.github/workflows/build.yml` — automatic debug APK build and artifact upload.
