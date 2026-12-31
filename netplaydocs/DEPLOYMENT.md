# Running a rendezvous server:

Before anything else, open the TCP port pair you want to use for the server (default is `47260` for the
control port, and `47261` for the relay port) on the machine you want to use for this, make sure
devices from outside the network can actually ping those ports to confirm they're working, then:

### The first and easiest way to run it is if you already have FreeJ2ME-Plus' jar

The standalone build already contains the server class, so there is nothing extra to compile at all.
Just run:

```bash
java -cp freej2me_plus.jar netplay.wan.RendezvousServer --control 47260 --relay 47261
```

In the machine you want to serve the relay from, and it's good to go (in fact, you don't even need the
--control and --relay arguments, they're there for future-proofing in case the netplay system gets more
robust later, or the implementation decides to change ports for whatever reason).

### The second is if you absolutely want only the server on the device

The server is three files in `src/netplay/wan` (`RendezvousServer`, `WanClient`, `DeviceIdentity`) and
they are all pure java, so any Java 1.5+ JDK works. You just need to clone the source and do:

```bash
javac -d relay src/netplay/wan/*.java
```

To build the required classes, then:

```bash
java -cp relay netplay.wan.RendezvousServer --control 47260 --relay 47261
```

To launch the relay server. Nothing else is really needed as the server is self-contained and keeps
everything in memory, logging is sent to Java's stdout, so you can delete the rest of the source
afterwards.

NOTE: `java -cp` must ALWAYS run from the root of the package. So you must point it at build/classes
if you want to use `java -cp relay netplay.wan.RendezvousServer` for example.

To keep any server logs after log out, you can `nohup` it:

```bash
nohup java -cp relay netplay.wan.RendezvousServer --control 47260 --relay 47261 > relay.log 2>&1 &
```
or install the unit file from the [run as a service](#Running-the-server-as-a-service-untested) section if you want this
server to run on boot and act like a dedicated one.

## Config keys and system properties (here mostly as an implementation guideline)

| Config key (in `freej2me.conf`) | System property | Purpose |
|---|---|---|
| `netplayRendezvous` | `mobile.bt.rendezvous` | server address, `host[:control[:relay]]`; empty disables WAN |
| `netplayDeviceName` | `mobile.bt.name` | the name peers see in listings |
| `netplayIdentity` | — | 32-hex secret generated on first use, and is wht the public key is derived from |

`Mobile.enableNetworking` gates the whole WAN path in the emulator and is **off** by default. The Netplay
dialog will notify you about it if you forget to enable the flag.

The `netplayIdentity` secret is generated only once per config generation, and deleting/regenerating it
makes the instance essentially become a "new device" to everyone in the network, and a public key read
out of somebody's listing is not reusable as a secret either, see [IMPLEMENTATION.md](IMPLEMENTATION.md)'s §4.4 for why that is.

---

## Server limitations:


### NAT hairpinning

This is pretty much the only one i've stumbled upon. With CGNAT, multiple devices share the same public IP
under a carrier, so in this case, the topology is something like this:

```
  PC A --|
         |-- CGNAT --> Public IP --> VPS/Server
  PC B --|
```

And whether a given carrier's CGNAT supports hairpinning is a complete crapshoot, some do, some (like mine)
don't. If a carrier doesn't support CGNAT hairpinning, you CANNOT have the relay server in the same CGNAT
public IP as any host or client. That's because a packet from A addressed to the relay will have the same
public IP that it, itself, has. For a visual example:

```
  PC A  --|
          |
  Relay --|-- CGNAT --> Public IP
          |
  PC B  --|
```

The problem here is that the packet goes out to the VPS and the reply is supposed to come back and be
routed to B, but the NAT has no idea which internal host to hand it to, or refuses the flow outright
because it has no idea how to do this sort of round-trip... the result then is that netplay works fine
between devices on different networks, but if either a client or a host share the same public IP as the
relay, that peer likely won't work properly depending on hairpinning support.

This is a bit of an edge case, and the only "fix" for this is technically using LAN or some sort of LAN
simulator like ZeroTier for those instances.

## What the server actually does

Four things, all in memory:

1. **Presence.** Each emulator keeps one TCP connection open and pings it every **15 s**. A connection
   silent for **30 s** (two missed pings) is dropped, so a crashed client disappears from listings on its
   own. A client that comes back after such a drop re-registers itself automatically (see the restart note
   above); the one thing it cannot do is reclaim a seat the server still thinks is occupied, so it waits
   out that 30 s and retries.
2. **Listing.** When a dialog opens or refreshes, the client asks for the peer list. The server returns
   everything currently hosted, minus the asker.
3. **Pairing.** A joiner asks for a specific host and service; the server mints a token, hands it to the
   joiner (`MATCH`) and tells the host which service is wanted (`JOINREQ`). The host may accept simply by
   connecting to the relay with that token — there is no accept/reject message.
4. **Relay.** Both sides connect to the relay port with the token and the server splices the two sockets
   byte-for-byte. It never inspects game traffic, and it cannot: there is no framing at that layer.

Tokens are 32 hex characters from `SecureRandom`. A token is single-use and dies with its session: a
pairing that is not completed within **30 s** is swept (checked every 10 s, and again whenever the server
is about to answer "relay capacity reached"), and a peer that attached to the relay without its partner
gets its socket closed by the same sweep.

Restarting the server is safe, and no player has to touch anything: each client notices the drop, retries
(with 1 s → 30 s backoff) and re-announces its identity and its hosted games as soon as the server is back
— typically within a second or two of it accepting connections. What a restart *does* cost is the game in
progress: every relay session dies with the server and nothing resumes it, so finish the match first if
you can. There is no persistence, no account database, and nothing on disk.

The opposite direction works too: players may launch the emulator before the server is up. Internet play
shows "offline, retrying" and comes online by itself once the server appears, with no restart and no
dialog reopen.

---

## Additional notes on server operation

- **Instance Capacity:** `--max-relays` counts *pairing* sessions currently under way. Spliced streams are
  pretty cheap (two threads, and an 8 KiB buffer that can actually be reduced in size later, it's
  8KB as a very sizable safety margin). Paired sessions are removed from the count as soon as they splice,
  and unpaired ones expire as they should. The default max is 255 but has no real upper limit.
- **Bandwidth:** The relay basically just forwards app traffic between instances, so a busy server
  sees about 2× the app's original traffic per session. Since JSR-82 was devised against very early
  versions of bluetooth, traffic will not amount to anything sizable even on big servers, so net bandwidth
  should be of no concern.
- **Logging:** The server logs presence, hosting, matches and expiries to stdout as normal, only actual
  server-side exceptions print a stack trace for debugging.
- **Transport Layer Security (TLS):** It has none. Self-host if that matters to you.

## Running the server as a service (untested)

```ini
# /etc/systemd/system/freej2me-rendezvous.service
[Unit]
Description=FreeJ2ME-Plus rendezvous server
After=network-online.target

[Service]
# Either the server-only build:
ExecStart=/usr/bin/java -cp /opt/relay netplay.wan.RendezvousServer --control 47260 --relay 47261
# ...or FJ2ME+'s jar, if that is what you want to use:
# ExecStart=/usr/bin/java -cp /opt/freej2me/freej2me_plus.jar netplay.wan.RendezvousServer --control 47260 --relay 47261
Restart=always
DynamicUser=yes

[Install]
WantedBy=multi-user.target
```

No, a `WorkingDirectory` is not needed, the itself server never reads or writes a file by default anyway.

`journalctl -u freej2me-rendezvous -f` then gives you the presence/match/expire stream, which is usually
all you need to know if there are any connection or server issues.

## Pointing a FreeJ2ME-Plus instance at your server

Also two ways to do that, one of them is with the commandline: add `--rendezvous=target.ip:47260:47261` to the
launch arguments.

And the other one is through the Standalone GUI:
1. **Settings → Enable Networking** (no restart required).
2. **File → Netplay - Find Players**.
3. Type the address in **Relay Address** — `target.ip` uses the default ports
   (47260 control, 47261 relay); `target.ip:47260:47261` lets you set them explicitly.
4. **Click 'Set Relay'**. The line under it will then either print out a simple
   `Internet play: <prefix> @ host:port` line once the link is up, or say tht it is
   retrying if the server is not reachable yet.

NOTE: In FreeJ2ME-Plus, if the address is malformed — a port outside 1–65535, more than
`host[:port[:port]]`, or a host address contains anything other than letters, digits,
`.`, `-` and `_` — the box turns red and the reason appears on the line below while the
current session keeps running, to indicate to users that they should look at the address
again and fix any issues.

Clearing the box and pressing **Set Relay** turns internet play off. Useful if you want to
use the `Enable Networking` flag only for J2ME app http connectivity and not netplay itself.
