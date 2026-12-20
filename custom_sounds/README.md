# Custom ability songs

Drop one audio file per artist in this folder (mp3, wav, ogg, m4a or flac) and the next GitHub build cuts
three ability sounds out of it. Artists without a file keep the synthesized beat.

| Artist        | File name to use           | Song you mentioned     |
|---------------|----------------------------|------------------------|
| Che           | `che.mp3`                  | Rest In Bass           |
| Nine Vicious  | `nine_vicious.mp3`         | U Fancy                |
| Pretti Fun    | `pretti_fun.mp3`           | Ice Cream              |
| Nettspend     | `nettspend.mp3`            | Shut Up                |
| Osamason      | `osamason.mp3`             | Off That               |
| xaviersobased | `xaviersobased.mp3`        | Love Hate              |
| Glokk40       | `glokk40.mp3`              | Home Alone             |
| Bleood        | `bleood.mp3`               | ikuknowhatudid         |

## Choosing the part of the song
`clips.json` says where each ability's clip starts (seconds) and how long it is. Ability 1 is the shortest and
ability 3 the longest. Edit `default`, or add a block for one artist, e.g. to start Che's ability 3 at 1:05:

    { "che": { "3": { "start": 65, "length": 6 } } }

If a start time is past the end of the file, that ability keeps the synthesized beat (the build log says so).

## Heads up
These are copyrighted recordings. Keep the clips short, and remember a public GitHub repo / release is a public
download. Playing them on your own server is your call; I can't clear the rights for you.
