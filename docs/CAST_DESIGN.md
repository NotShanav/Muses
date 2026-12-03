# Cast design (Chromecast, Google Home Mini, other Cast devices)

Goal: send what Muses plays on the PC to a Cast device on the same Wi-Fi. Parts: discovery (P17), protocol client (P18), the audio server on the LAN (P19), UI (later).

## How it fits together

```
Muses (PC)                                   Cast device
  CastDiscovery  ---- mDNS _googlecast._tcp ---->  (announces itself)
  CastSession    ---- TLS :8009, CastMessage --->  (control)
  LAN audio server <--- HTTP GET (audio URL) ----  (the device fetches the audio itself)
```

The device does not receive audio from the PC over the control connection. The PC sends a URL, and the device downloads and plays it. So the PC must serve the audio over HTTP on the LAN (P19), and the URL must use the PC's LAN address, not `localhost`.

## 1. Discovery

- Devices announce service type `_googlecast._tcp.local.` over multicast DNS.
- TXT keys used: `fn` friendly name, `md` model, `id` device id. Others (`ca`, `st`, `ic`, `ve` ...) are ignored.
- Address and port come from the SRV and A records. The port is normally 8009.
- Library: JmDNS 3.5.9 (`org.jmdns:jmdns`), the one library the owner allowed for Cast.
- Rules: accept only private IPv4 addresses (10/8, 172.16/12, 192.168/16). Listen only while the device picker is open: `start()` when it opens, `stop()` when it closes. JmDNS is bound to the first up, non-loopback interface with a private IPv4 address so a VPN or VM adapter is not used.
- Code: `cast/CastDevice.kt`, `cast/CastDiscovery.kt` (`CastDiscovery`, `JmdnsCastDiscovery`, `CastDeviceParser`).

## 2. Control connection

- A TLS socket to `host:8009`. The certificate is self-signed per device, so normal validation cannot work. Trust-all is allowed for this one socket only, and only when the host is a private IPv4 address.
- Messages are protobuf `CastMessage`, each preceded by a 4-byte big-endian length (the length of the protobuf bytes, not counting the prefix).
- `CastMessage` fields: `protocol_version` (1, always CASTV2_1_0 = 0), `source_id` (2), `destination_id` (3), `namespace` (4), `payload_type` (5, 0 string / 1 binary), `payload_utf8` (6), `payload_binary` (7).
- Ids: sender `sender-0`, platform receiver `receiver-0`. After an app launches, messages to the app go to its `transportId` instead of `receiver-0`.
- Payloads are JSON text with a `type` field. Requests carry an increasing `requestId`; the device echoes it in the reply.

## 3. Namespaces

| Namespace | Used for |
|---|---|
| `urn:x-cast:com.google.cast.tp.connection` | `CONNECT` and `CLOSE`. Needed once to `receiver-0` and once to the app's `transportId`. |
| `urn:x-cast:com.google.cast.tp.heartbeat` | `PING` / `PONG`. |
| `urn:x-cast:com.google.cast.receiver` | `GET_STATUS`, `LAUNCH`, `STOP`, `SET_VOLUME`; replies `RECEIVER_STATUS`. |
| `urn:x-cast:com.google.cast.media` | `LOAD`, `PLAY`, `PAUSE`, `SEEK`, `STOP`, `GET_STATUS`; replies `MEDIA_STATUS`. |

## 4. Session order

1. Open TLS to `host:8009`.
2. `CONNECT` to `receiver-0` (connection namespace).
3. `GET_STATUS` (receiver namespace) to see what is running.
4. `LAUNCH` app `CC1AD845` (the Default Media Receiver). It plays an audio or video URL with no custom receiver page.
5. Wait for a `RECEIVER_STATUS` whose application list has that app with a `transportId` (and `sessionId`).
6. `CONNECT` to the `transportId`.
7. `LOAD` on the media namespace, to the `transportId`: `media` (`contentId` = URL, `contentType`, `streamType` BUFFERED, `metadata` with title, artist, images), `autoplay`, `currentTime`.
8. Then `PLAY`, `PAUSE`, `SEEK` (`currentTime`), media `STOP`, all carrying the `mediaSessionId` from the latest `MEDIA_STATUS`. Volume is receiver-wide: `SET_VOLUME` with `volume.level` 0..1.
9. Heartbeat: send `PING` about every 5 s and answer every `PING` with `PONG`. 15 s with nothing received means the device is gone.
10. Leaving: `STOP` the receiver app if Muses launched it, send `CLOSE`, close the socket. No socket stays open when not casting.

## 5. Limits to tell the owner

- No desktop equaliser, crossfade or any other desktop audio processing while casting: the device plays the file itself.
- Gapless and Automix transitions are the device's, not Muses'.
- The PC must stay on and awake, and the audio server must be reachable (firewall prompt on Windows).
- The device must be on the same network as the PC. Guest networks and client isolation block it.
- Lyrics, seeking and volume come from the device's reported state, so they can lag by a poll.

## 6. Security

- Trust-all TLS only for private IPv4 hosts and only for the Cast socket.
- The audio server (P19) must hand out unguessable URLs and serve only what is being cast.
- Nothing is sent to a device that was not picked by the owner.

## 7. Plan

| Prompt | Part |
|---|---|
| P17 | This note, JmDNS dependency, `CastDevice`, discovery |
| P18 | `CastProtocol`, `CastChannel`, `CastSession` |
| P19 | LAN audio server |
| later | Picker UI, wiring to the player, settings |
