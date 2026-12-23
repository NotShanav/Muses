# Security notes: cross-device sync (Muses Handler + Muses desktop)

Protocol version 2. Phone and computer must both be updated together; version 1 is gone.

## What is protected
| Threat | What happens |
|---|---|
| Someone on the same Wi-Fi listens in | Everything after pairing is AES-256-GCM sealed. Pairing itself uses a one-time ECDH key exchange, so a listener learns nothing about the secret or the code. |
| Someone on the Wi-Fi sends the computer fake "now playing" data | Rejected: it does not open under the paired phone's secret. |
| A stranger answers the phone's search for the computer (public Wi-Fi) | The phone only trusts an answer after it proves it knows the secret. A stranger gets nothing and cannot redirect the phone. Sealed data goes only to the address the computer proved itself at. |
| A recorded message is sent again later | Refused: every message has its own random value (remembered), a timestamp that must be within 5 minutes, and replies carry the request's own timestamp. |
| Guessing the pairing code | 6 digits, valid 5 minutes, used once, never sent over the network, five wrong tries lock pairing for a minute and discard the code. A guess needs an online attempt; it cannot be checked offline. |
| Someone hammering the server | Callers that keep failing are blocked for a minute; the server has a bounded thread pool and 8 KB bodies. |
| The listener being reachable from the internet | It only answers private-network and loopback addresses. (Do not port-forward it.) |
| The phone leaking other things | Only title, artist, length, playing, position, speed leave the phone. Notifications are not read. Only music apps are listened to by default. Only works on Wi-Fi. |
| Logs | The computer logs only "update #n playing/not playing", never a title. The phone has no logging. |

## Finding the laptop
The phone searches by broadcast and, if needed, by a quick scan of its own subnet for the Muses port. Both
send only a plain "are you Muses?" and no secret, and an answer is never trusted until it proves it knows the
pairing secret. The Windows Firewall button adds two inbound rules for only the handoff ports (TCP 47631-47638,
UDP 47632) and only when you press it.

## What is not protected (be aware)
- **Pairing happens at home.** A person who can actively intercept your Wi-Fi at the exact second you pair
  (not just listen) could get in the middle. Pair on a network you trust, once.
- **The secret is stored in app-private storage** on both devices (not hardware-wrapped). Someone who can
  read Muses' settings file as you, or who has root on the phone, can pair as the phone. Same trust level
  as the rest of Muses' saved settings. "Forget all phones" / "Forget this computer" remove it.
- **Traffic analysis:** someone on the Wi-Fi can see that the phone and computer talk, and how often.
- **The computer name** is shown to the local network by the `hello` route and discovery answer.
- **Search:** the title and artist the phone reports are used as a normal Muses search (so they reach
  YouTube Music like any search you type). They are never executed or written anywhere else.
- Windows Firewall will ask the first time the listener starts: allow **Private networks only**.
