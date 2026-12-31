# Netplay interoperability reference

This document contains implementation details, as well as what an independent implementation needs in order
to interoperate with FreeJ2ME-Plus' Netplay logic.

For reference, this is written against the first revision of the online Netplay protocol (`PROTO_REV = 1`),
and any major changes WILL increase the revision and turn any older implementations incompatible as a result.

Also note: LAN and WAN are completely independent layers, so other implementations can do either of them, or
both.

This one is mostly about the server-side functionality, for any client/server usage information and similar,
please refer to [DEPLOYMENT.md](DEPLOYMENT.md) instead.

## 0. How it works on a higher level

This netplay implementation was built to be as simple as possible, acting only as a data transport emulation
layer rather than a more robust netplay system with accounts, credentials, etc (e.g. the likes of RPCS3's RPCN).

All this does is give a MIDlet/Appli a working Bluetooth/JSR-82 stack and lets it communicate with emulator
instances running the same application or a compatible one. In usual JSR sense, the critical parts of the
implementation, and what we actually implement is just JSR-82 as well as the transport layer, anything above
that is dictated entirely by the app, which means that:

- 1. The application is solely responsible about what, when and how packets get processed, so it stands to
  reason that it is ALSO the one that dictates how often communication must happen, and for how long. What
  this means is that an app that needs sub-10 ms round trips will play badly over a relay, BY DESIGN. Nothing
  we can really do to change that without resorting to some really hacky solutions.
- 2. With the implementation using a Star topology, each joiner must open its own connection to the host with
  the relay acting as the central hub, and each joiner negotiates only one `CONNECT` at a time (see Sections 4.2/4.3),
  so a full mesh is more prone to latency problems and the relay going down is also prone to cause far more trouble
  in a Star topology, but it has the advantage of being a much simpler implementation than a mesh topology
  (especially because in this one's case it just extends from the LAN implementation which is Star by design).

## 1. Basic connection layer map

```
   MIDlet
     │  calls JSR-82: Connector.open, DiscoveryAgent, L2CAPConnection...
     ▼
   the JSR-82 surface (in Section 2)
     │
     ├── LAN: multicast discovery + direct TCP                   (in Section 3)
     └── WAN: control connection + relay through a server        (in Section 4)
     │
     ▼   lowest layer, containing the TCP stream between emulators, which
     carries the app's bytes (L2CAP B-frames or raw RFCOMM data, in Section 2)
```

A compatible implementation MUST match the following:

- 1. The JSR-82 surface as far as what the app can see goes (Section 2, which means non-user-facing parts
of it can be implemented in whichever way fits the rest of the source) as well as the L2CAP frame header.
- 2. (optional, LAN) The LAN announcement datagram and service record encoding (explained in Section 3).
- 3. (optional, WAN) The control protocol, peer row and relay header (explained in Section 4).

Anything outside of these is given free-reign to the developer... threading, data structires, how peers
get their addresses, etc.


## 2. The JSR-82 surface (the one applications actually interface with)

Apps are written against JSR-82, so it has to be reproduced for interoperability.

### Connector routing

| URL | Returns |
|---|---|
| `btl2cap://localhost:<uuid>[;params]` | `L2CAPConnectionNotifier` |
| `btl2cap://<addr>:<psm>[;params]` | `L2CAPConnection` |
| `btspp://localhost:<uuid>[;name=x]` | `StreamConnectionNotifier` |
| `btspp://<addr>:<channel>` | `StreamConnection` |

Matching is by literal prefix (`btl2cap://localhost`), before any other kind of `Connector` scheme
handling.

### L2CAP URL parameters

| Parameter | Default | Clamp |
|---|---|---|
| `ReceiveMTU` | `0x02A0` (672) | min `0x30` (48), max `0xFFFF` (65535) |
| `TransmitMTU` | `0x02A0` (672) | min `0x30` (48), max `0xFFFF` (65535) |

Names are case-insensitive and ANY unknown parameters are collected and then ignored.

### PSM allocation

Server-side `btl2cap://localhost` URLs get a synthetic PSM starting at `0x1001`, +2 per notifier (because
Bluetooth PSMs are odd numbers), wrapping back to `0x1001` past `0xFFFF`. The PSM DOES travel between
netplay instances, bundled in the *service record* (see section 3.2).

### L2CAP framing (critical for L2CAP functionality)

Each L2CAP packet between two emulators is pretty much the standard L2CAP B-frame:

```
 |---------------------------------------------------------------|
 |         length (uint16, BE)           |      CID(uint16)      |
 |---------------------------------------------------------------|
 |                     payload (length bytes)                    |
 |---------------------------------------------------------------|
```

This is only noted here because other implementations MUST match it. Frame it differently and the
connection "succeeds" but then hangs forever.

Other than the basic `length` checks and excess discard for MTU, whatever you do with the `CID` field
doesn't matter as long as it doesn't break connection. FreeJ2ME-Plus has no intention of simulating an
actual BT device so it always assigns a constant `0x0040` (the first valid dinamically allocated CID in L2CAP)
to it but doesn't care at all about whichever `CID` it receives.

### Service records

`LocalDevice.getRecord(notifier)` returns the `ServiceRecord` for an L2CAP notifier while
`RemoteDevice.getRemoteDevice(connection)` returns the peer itself. Records are reconstructed from the service
entries in discovery announcements (see section 3.2) rather than exchanged as SDP PDU byte streams, making the
implementation much simpler.

This is because the entire SDP protocol has no real reason to exist here. FreeJ2ME-Plus is not a real device,
and again, nor does it care to be one... and JSR-82 only exposes records through `ServiceRecord` anyway, so
applications never know about this discrepancy.

What they CAN see is the attribute set, which in a record, is:

| ID | Attribute | Value |
|---|---|---|
| `0x0000` | ServiceRecordHandle | record handle |
| `0x0001` | ServiceClassIDList | the service's UUID |
| `0x0004` | ProtocolDescriptorList | `L2CAP <psm>` for L2CAP services or `L2CAP 3` + `RFCOMM <channel>` for RFCOMM ones |
| `0x0005` | BrowseGroupList | public browse root (`0x1002`) |
| `0x0006` | LanguageBaseAttributeIDList | `en`, UTF-8, base `0x0100` |
| `0x0100` | ServiceName | the service name that the host announced |

So we emulate the attributes instead of the entire protocol.

### RFCOMM

RFCOMM here is also simpler than the real thing. The real thing is implemented on top of L2CAP and has its own
frames, a mutiplexer on DLCI 0 for param negotiation, as well as credit-based flow control... none of this is
done here and the entirety of  `btspp://` is just a thin `StreamConnection` over a TCP socket with no framing
of any kind, meaning that the stream is entirely raw. Channel numbers are not negotiated either, they are
recorded in the service entry and used as a lookup key, and as RFCOMM, channels go from 1 to 30.

A MIDlet that publishes `LocalDevice.getRecord(notifier).getConnectionURL(0, false)` is in reality handing out
its own device address, and the peer then opens that string directly. The address is thus derived from the
netplay identity rather than generated on each launch, so the same URL resolves on the LAN and over the relay...
which also simplified the implementation quite a bit.

## 3. LAN interoperability

### 3.1 Announcement datagram

These are sent via UDP every **3000 ms** (every **375 ms** while no peer is known yet, so a cold start discovery
is faster) to up to four destinations:

| Destination | Purpose |
|---|---|
| `239.47.250.1:47251` | multicast (TTL 1), which is the primary order-independent path |
| `255.255.255.255:47251` | broadcast fallback |
| `127.0.0.1:47251` | same-machine instances (good for quick testing on early impls.) |
| `<directPeer>:<port>` | `--netplay=` launch argument, optional |

Payload is a single UTF-8 line with no trailing newline in the following format:

```
BT_ANNOUNCE <btAddr> <ip> <listenPort> <friendlyName> <jar> <md5> <services>
```

Fields are separated by exactly one space and parsing MUST split with a limit of 8
(`message.split(" ", 8)`) so the services field keeps its internal formatting.

| # | Field | Notes |
|---|---|---|
| 0 | `BT_ANNOUNCE` | announcement marker |
| 1 | `btAddr` | 12 uppercase hex, but is compared case-insensitively |
| 2 | `ip` | sender's IPv4, used when the packet arrived via loopback |
| 3 | `listenPort` | the sender's exclusive listening port (see Section 3.4) |
| 4 | `friendlyName` | device's human-readable name, percent-encoded |
| 5 | `jar` | filename, or `-` when nothing is loaded, percent-encoded |
| 6 | `md5` | file's MD5 hash, or `-` when nothing is loaded |
| 7 | `services` | `-`, or `|`-separated records |

`BT_PROBE <same fields>` is pretty much the same payload with a different marker, and that's because it asks
peers to answer an announcement round right away, and receivers treat it as an announcement plus a request to
reply... necessary to make connections far more reliable, especially inapp when exchanging services and linking
together.

All eight fields are REQUIRED. The protocol drops anything shorter than that (`parts.length < 8`), and every
revision in this series sends all of them (can change in the future, and will be noted if so).

### 3.2 Service record encoding

Defined as six field per record:

```
<psm>;<uuid>;<tcpHost>;<tcpPort>;<serviceName>;<L2CAP|RFCOMM>
```

And joined with `|`. Records with less than these are skipped entirely. `psm` and `tcpPort`
are decimal, and `uuid`, `tcpHost` and `serviceName` are percent-encoded.

Note: UUID normalisation is REQUIRED for interop, as short UUIDs expand through the Bluetooth base UUID to 32
hex chars, no dashes. Example:

```
0000xxxx-0000-1000-8000-00805F9B34FB
```

So `1101` and `0000110100001000800000805F9B34FB` must compare equally in both directions. Dash-separated
forms are stripped before comparison. Netplay sends the 32-hex form (`UUID.toFullString()`).

### 3.3 Percent encoding

Only applies four substitutions, applied in this order when encoding:

| Raw | Encoded |
|---|---|
| `%` | `%25` |
| ` ` | `%20` |
| `;` | `%3B` |
| `\|` | `%7C` |

Decoding is the reverse (space, semicolon, pipe, then percent). Only these four are escaped because we aren't
really exchanging complex URLs or anything like that.

Note: A field MUST NOT contain a literal newline.

### 3.4 The exclusive-port rule (this is what makes discovery work)

Each instance binds an ephemeral UDP port for receiving and advertises it in field 3. Port `47251` is
only used for sending, though it is also listened on as an additional path.

DO NOT make the shared port the only receive path, on some stacks a datagram sent to a `SO_REUSEADDR` port
reaches only the newest binder's socket, which makes host discovery depend entirely on startup order.

Because a peer may only ever hear the shared port, EVERY announcement received must be answered
directly to `<source-address>:<advertised-port>`, (this implementation rate-limits to one reply per peer
per **7000 ms**). One direction of connectivity is enough to establish both. Self-filtering is done by
`btAddr` so that same-machine instances can work. If a peer remains silent for more than **10000 ms**,
it expires and is then removed from others' lists.

### 3.5 Direct-peer hint

`--netplay=<ip>[:<port>]` (or also the `-Dmobile.bt.peer=` System Property) adds a fifth send destination,
meant for networks where multicast and broadcast are both filtered and peers can't find each other without
it.

Note: This is a **LAN-only** mechanism, and not to be confused with online netplay that uses a different
flag/endpoint (see Section 4).

## 4. WAN interoperability

First of all, it needs two TCP ports, both inbound and on the relay only:

| Default Port | Purpose |
|---|---|
| 47260 | control connection (default, `--control`) |
| 47261 | relay (default, `--relay`) |

Note: You can change these to whatever, but instances are then required to connect with `address[:port[:port]]`
rather than passing only the server's address.

### 4.1 Control connection

Line-delimited UTF-8, `\n` terminated, arguments are space-separated. The last argument is just free text running
to EOL, so it needs no quoting or escaping at all. Clients MUST NOT send `\r`.

Example of the handshake layout (initiated by the client):

```
C: ISON 1 <pubkey> <name>
S: PROTO 1
S: OK
```

`pubkey` is 32 hex chars and `name` is free text (no percent-encoding since the line is delimited, so only CR/LF
matter and those are folded to spaces anyway).

Failure modes, all of which close the connection after the `ERR` tag:

| Condition | Response |
|---|---|
| first line is not 4 fields starting with `ISON` | `ERR badproto expected ISON` |
| protocol number is not 1 | `ERR badproto this server uses protocol version 1` |
| pubkey is not 32 hex chars | `ERR badauth pubkey must be 32 hex chars` |
| that pubkey is already online **and** still talking | `ERR inuse that identity is already online` |

The last one has an extra significance: an identity is claimable by anyone because there's no credential/account
system (see Section 4.4), so the server refuses a second claim while the one already online has sent a line within
the presence window. Only a silent instance is replaced after the expiry interval.

Note: After the handshake, the client sends `PING` every **15000 ms** and the server drops a connection that
has been silent for **30000 ms** (two missed pings), which is also how dead hosts leave the listings.

Commands (from instance to server):

| Command | Response | Meaning |
|---|---|---|
| `PING` | `PONG` | basically keepalive |
| `SETNAME <name>` | — (no reply) | instance renamed itself |
| `JAR <md5> <name>` | `OK` | which app the instance device has loaded (see Section 4.1a) |
| `HOST <psm> <uuid> <tcpPort> <proto> <appName>` | `OK` | instance is advertising a hosted service |
| `UNHOST <psm>` | `OK` | withdraw that instance's hosted service at the given PSM |
| `LIST` | `PEERS <n>` + n lines | instance is requesting the server's peer list (asker is excluded) |
| `CONNECT <hostPubkey> <psm>` | `MATCH <token>` | instance is requesting a session |

`proto` in this case is either `l2cap` or `rfcomm` and is REQUIRED: a `HOST` with fewer than six fields is
rejected as `ERR protocol HOST needs 5 arguments`, because a joiner, of course, has to know whether the number
has been handed is a PSM or an RFCOMM channel. `appName` may be empty (becomes a trailing space) so that
instances can just link up and decide what to run later, and may also contain spaces.

`CONNECT` answers `ERR notfound` when the host or that psm is not registered, and `ERR ratelimit` when the
server is already pairing `--max-relays` sessions.

Commands (from server to instance):

| Message | Recipient | Meaning |
|---|---|---|
| `JOINREQ <token> <joinerPubkey> <psm>` | host | someone wants to join the instance, and on which service |

Peer list line format:

```
<pubkey> <psm> <uuid> <proto> <appName> | <md5> <jarName> | <hostName>
```

Both `" | "` separators are found from the **right** (`lastIndexOf`), and only the text to the left of the
second one is actually split, with a limit of 5. So `appName` may contain spaces *and* the separator itself,
while `hostName` (free text, ALWAYS last) stays entirely unambiguous. `uuid` arrives in its 32-hex full form,
and `<md5>`/`<jarName>` are the jar info segment (see Section 4.1a) with `-` for unknown/empty.

A host name containing `" | "` shifts the split left, so the tail of the name becomes the listed host name
and the jar fields are read out of the middle of the name. The peer still lists — wrong jar, truncated name.
Cosmetic, and it takes someone typing `" | "` into their own device name.

Note: Values MUST NOT contain CR or LF. The last argument runs to EOL, so a newline inside a value also starts
a new command. This is by convention, example: The `;name=` parameter of a MIDlet's `btl2cap://localhost:`
URL becomes the advertised app name, so a app could send `Shooter\nHOST 4099 <uuid> 9999 l2cap Fake` and
publish a fake hosted service into every peer's dialog. Implementations MUST flatten CR/LF in every
value before it reaches the transport wire (FreeJ2ME-Plus folds them to spaces in `WanClient.sanitize`). The
server executes exactly what it is given, as any basically line-based protocol does.

Errors are in `ERR <code> <message>` format. Codes actually emitted so far: `badproto`, `badauth`, `inuse`,
`notfound`, `ratelimit`, `protocol`, `unknown`. A server error MUST NOT affect the client outside of the
connection itself, meaning that, for example, a badauth shouldn't make the connecting client crash.

### 4.1a About the jar segment: what a potential host currently has loaded

LAN announcements have always carried the loaded MIDlet's file name and MD5 since day-one (see Section 3.1,
fields 5 and 6), and FreeJ2ME-Plus' Netplay Dialog UI uses both: *Select JAR (host is running: X [md5])*,
plus a warning when the file names differ. Over the relay it travels on the control connection:

```
Client: JAR <md5> <name>
Server: OK
```

- `<md5>` is the jar file's MD5 hash as 32 hex chars (case-insensitive and the server folds to lowercase)
  or `-` for unknown/empty. Anything else is `ERR protocol JAR md5 must be 32 hex chars` because it's not
  a valid MD5, and, like every `ERR`, it does **not** close the connection or directly affect the client.
- `<name>` is the file name, or `-` for unknown/empty. It is percent-encoded and capped at 120 characters
  after decoding, because it also has to survive inside a space-delimited `LIST` row where it is not the
  last field.
- The escape set is **not** the LAN table in section 3.3: `%`, space, `|` and C0 control characters are
  escaped as `%25`, `%20`, `%7C`, `%XX` and `;` needs no escape here at all. Decoded escapes are always
  in ASCII, so we don't have to involve any UTF-8 reassembly.
- The md5-name pair is stored per device, as several `HOST` rows from one pubkey can carry the same
  jar (common if one instance hosts more than one service), and also mirrors the reality of each emulator
  having one app loaded.

Clients send it AFTER `ISON`, then again after every reconnect (the server keeps no state across a drop,
see Section 4.5), and yet again whenever a different jar is loaded so a mid-session app swap does not
leave an outdated listing around.

Note: Apps MAY be (and often are) loaded before the networking layer even exists, so implementations must
hook this event to be sent when the layer gets created as well, otherwise an instance that loaded an app
THEN created the layer will report itself as having nothing loaded.

### 4.2 Relay connection

Raw byte splicing done on port 47261 (relay port). First line is:

```
RELAY <token> <role> <pubkey>
```

`role` is `H` (ROLE_HOST owner of the hosted psm) or `C` (joiner, ROLE_CLIENT). All four fields are REQUIRED
as the server closes any header with fewer and answers `ERR badauth` (then closes) when the pubkey does not
match the party the token was created for. A token is 32 hex chars (16 bytes of `SecureRandom`).

Everything after the newline is passed through untouched in both directions and the server does not care for it.
If either side closes, both are then closed. The server waits **30000 ms** in the header phase for a peer that
has not arrived yet, a join tims out after **8000 ms** and a single-ended attachment is cleaned up after the
session TTL (see below).

Note: Read the `RELAY` header byte-by-byte until `\n`. A buffered reader will consume app bytes that arrive
immediately behind the header, and those are unrecoverable resulting in a "connection" that then immediately
hangs the app.

### 4.3 Session lifecycle

Visually, it looks like this:

```
client/joiner                   server                           host
  │ CONNECT <hostKey> <psm>       │                               │
  ├──────────────────────────────►│                               │
  │                               │ JOINREQ <token> <clientKey> <psm>
  │                               ├──────────────────────────────►│
  │ MATCH <token>                 │                               │
  │◄──────────────────────────────┤                               │
  │                                                               │
  │ RELAY <token> C <clientKey>   │   RELAY <token> H <hostKey>   │
  ├──────────────────────────────►│◄──────────────────────────────┤
  │◄════════════════ raw bytes ═══╪═══════════════════════════════►│
```

Acceptance is IMPLICIT: The host dials the relay for a token it wants to pair to and the server just pairs
the streams. There is no accept/reject message (MAY be added in later protocol revision), and a host that
ignores an incoming `JOINREQ` simply never connects and the joiner/client eventually times out, the same also
happens if the joiner tries to connect to a PSM that the host is no longer hosting or never even hosted to
begin with.

A session not spliced within **30000 ms** (`SESSION_TTL_MS`) is dropped by a cleaner running every **10000
ms**, which also runs just before every capacity check (so we don't report being full without actually being
so), and both of its sockets are closed. This is what frees an abandoned `CONNECT` command, and what reaps
a peer whose partner never connected either. Once a pair is spliced the pairing session entry is removed
since it has been completed.

### 4.4 Device identity

The public key also doubles as the routing address of a device: `CONNECT` names a peer by key and listings
are also keyed by it. So identity MUST persist across launches, or a host looks like a new device every time
it restarts. Any 32-hex string works on the wire and a compatible implementation doesn't even need to derive
it like FreeJ2ME-Plus' implementtion does (32-hex secret `netplayIdentity` in the emulator's config,
pubkey = `SHA-256(secret.toLowercase())[0..15]`, hex, and the secret obviously MUST NOT leave the device).

The public key does not serve as a credential, it's to be treated as just a device handle. It is printed in
every listing, the server stores nothing else, and `ISON` sends it all around. Thus anyone can claim any
identity and the only defense layer is the simple `ERR inuse` rule in Section 4.1, which stops a claim from
kicking a *live* peer. Signature exchange is not part of protocol rev. 1 either (but a future version MAY
require a signature over a server nonce which is more robust, just not deemed necessary right now).

### 4.5 Client reconnect behaviour

Not part of the protocol per se, but a client that skips it looks broken in a way that is very easy to
misdiagnose as a server bug (FreeJ2ME-Plus itself fell for that early on). When the control connection dies
the peer simply vanishes from everyone's listing, so the client:

1. Attempts the very first connectio in the background and a missing server is reported "offline, retrying"
   instead of a stall, and a client launched before the server still ends up online when it appears due to that.
2. Retries with a backoff of 1s, 2s, 4s, and caps at 30s indefinitely. The first retry is quick because a
   server restart is also extremely quick, so it gets picked up again very fast.
3. Re-runs the handshake and re-publishes after reconnecting, sending an `ISON` then a `HOST` for every service
   it is still hosting, then `JAR` (see Section 4.1a) and `LIST`. The server never keeps any state across a
   restart and cannot know the reconnecting client is the one that hosted something before. This is intentional
   to keep the server itself pretty minimal (it IS only a basic relay after all).
4. Clears the peer list as soon as the connection died, and any  `CONNECT` waiting for a `MATCH` fails
   immediately so that it doesn't waste time waiting for the timeout because it is pretty much a given that
   that connection won't succeed.
5. Finally: treats `ERR inuse` as "try again", because if the old connection died without the server noticing
   (due to a quick outage) the new `ISON` is refused while the server still believes the previous connection is
   live, so once it gets pruned up, the client's very next try is expected to succeed.

A clean `shutdown` (dialog closed, emulator closing) though, stops the retry loop entirely.

## 5. Known limitations (some are also in DEPLOYMENT.md)

- **Transport Layer Security (TLS):** It has none. Self-host if that matters to you.
- **Identity is just a device handle:** (see Section 4.4). `ERR inuse` prevents takeover of a live peer but
  doesn't really authenticate anything.
- **The jar identity is completely self-reported:** Any client can claim any file name or MD5 and the server
  only checks that it is 32 hex chars. This is to be treated ONLY as a compatible app indicator rather than
  any kind of integrity check (but since no jar is sent, in theory this isn't a vulnerability in itself).
- **Reconnect only covers presence:** The control link is re-dialed and hosted services re-published
  (see Section 4.5), but a app already running over a relay is completely gone and any matches in-progress
  are also lost. This one is a good candidate for the next protocol revisions, but may also be tons of work...
- **Retries never give up and have no jitter:** Which means any instance with a mistyped rendezvous address
  keeps sending TCP SYN messages for as long as the process exists. Not ideal, but also not a big deal.
- **Server is in-memory:** A restart loses every registration and pending session and clients must re-register
  by reconnecting and republishing themselves (see Section 4.5). This is more of an implementation detail
  than anything else, the plan was to keep the server as simple as possible.
- **Server DOES NOT check input contents:** It only validates types (hex, integers, field counts) so a
  hostile client CAN advertise a misleading app name or spam registrations. Griefing mitigation is out of scope,
  but MAY become part of a later protocol revision.
- **Possible edge case:** A service record exists as soon as the notifier is created, but the MIDlet's
  `acceptAndOpen()` may be called later (such as after a menu). Until then the host's TCP listener is not
  accepting and a joiner blocks until the connect timeout. In relay mode the stream is established anyway and
  the joiner sees no data until the host accepts, but still this is a MIDlet behaviour issue that i can't
  think of a good transport-level fix for it, if there even is any.

## 6. Implementation references

These are the FreeJ2ME-Plus files that contain the most relevant parts of this implementation, for examination
as well as verification:

| File | Role |
|---|---|
| `javax/bluetooth/impls/NetworkTransport.java` | LAN discovery, peer map, service registry, internet peers |
| `javax/bluetooth/impls/L2CAPConnectionImpl.java` | L2CAP framing andd LAN/relay resolution |
| `javax/bluetooth/impls/L2CAPConnectionNotifierImpl.java` | listening and service publication |
| `javax/bluetooth/impls/RFCOMMConnectionImpl.java` | RFCOMM over TCP |
| `javax/bluetooth/impls/WanLink.java` | JSR-82 <-> WAN glue, and hosted-service registry |
| `netplay/wan/WanClient.java` | control connection, reconnect, and relay attaching |
| `netplay/wan/RendezvousServer.java` | presence, listing, sessions, relay |
| `netplay/wan/DeviceIdentity.java` | persistent device identity |
