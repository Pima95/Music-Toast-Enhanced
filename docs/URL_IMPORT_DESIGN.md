> Historical development record; earlier decoder behavior and isolation results do not apply to the Java-only implementation. See [current decoder design](DECODER_DEPENDENCIES.md).

# Online music source design (proposal, not implemented)

## Requested interface
Keep the existing URL input under Available and the adjacent Add button. Support individual YouTube video references (watch?v= and youtu.be) and playlist references (playlist?list=). When both video and playlist IDs are present, offer an explicit choice of the video or the playlist. Use a vanilla music disc for an individual video and a jukebox for a playlist. Keep Spotify out of scope. Use the same Available/Selected transfer and order controls. Playlist references are one grouped entry, not dozens of independent top-level packs.

## Metadata
YouTube Data API playlistItems.list can enumerate public/unlisted playlist items without personal OAuth authorization, using an API key and pagination (up to 50 items per request). Retrieve video IDs, titles and ordering; playlists.list provides playlist metadata; videos.list can supply details. Private playlists require authorization and are excluded initially. Handle inaccessible/deleted videos, duplicates, quota, cancellation and timeouts. Avoid putting a secret developer credential in the distributed JAR. A public API key strategy, service terms and any persistent metadata refresh requirements need review before implementation.

Official references:
- https://developers.google.com/youtube/data/reference/rest/v3/playlistItems/list
- https://developers.google.com/youtube/data/reference/rest/v3/playlists/list
- https://developers.google.com/youtube/data/reference/rest/v3/videos/list

## Playback is a separate decision
The Data API does not provide an authorized raw audio stream. YouTube developer policies prohibit separating audio/video and hidden background players, so a normal YouTube URL cannot simply be converted into a background soundtrack by FFmpeg. Public availability is not permission to download or extract audio. Do not promise or implement that path without express authorization. An approved visible embedded player would have different behavior from the current native Minecraft music pipeline. Direct HTTPS media links to files supplied by their authorized host, and authorized playlists/manifests of such files, are alternative candidates for native playback using the existing bundled decoder. Review YouTube terms, player requirements, and content rights before any implementation.

- https://developers.google.com/youtube/terms/developer-policies
- https://developers.google.com/youtube/terms/required-minimum-functionality

No backend, API credentials, downloads, streaming, URL storage or playback is added by this phase. The Add button remains disabled pending the design decision.

## Implemented phase 7A

Explicit offline direct HTTPS import, and static M3U/M3U8 lists of up to 16 absolute HTTPS media URLs. No redirects, HLS, relative paths, IPv6-only hosts, dynamic manifests or YouTube/Spotify. Converted files live in tracks, with a generated MTE- prefix; a playlist is a folder pack. Add does not enable playback; select and Done. URLs are not retained or logged. See SECURITY_MEDIA.md for limits and residual risks.
