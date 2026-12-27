// Writes encoded.txt: messages as the web extension encodes them, for PartyProtoTest to match.
// Run it again when the extension's lib/proto.js changes:
//   node encode.mjs <path to web-extension> > encoded.txt
import { pathToFileURL } from 'node:url';
import { resolve } from 'node:path';

const { encode } = await import(pathToFileURL(resolve(process.argv[2], 'lib/proto.js')));

const track = {
  id: 'a354W0000046V5fQAE', title: 'Émile’s “Test” 🎧', artist: 'A', album: 'B', duration: 1500000,
  thumbnail: 'https://x/y.png', suggestedBy: 'Sam',
};
const bare = { id: 'b', title: 'Second' };
const cases = {
  capabilities: ['client_capabilities', {
    supportsProtobuf: true, supportsCompression: true, clientVersion: 'odyssium-android/1', features: ['replace_queue'],
  }],
  create: ['create_room', { username: 'Zoë' }],
  join: ['join_room', { roomCode: 'ABCD1234', username: 'Sam' }],
  leave: ['leave_room', {}],
  approveJoin: ['approve_join', { userId: 'u1' }],
  rejectJoin: ['reject_join', { userId: 'u1' }],
  kick: ['kick_user', { userId: 'u1', reason: 'Bye' }],
  makeHost: ['transfer_host', { newHostId: 'u1' }],
  ping: ['ping', { clientTime: 123456789012, sequence: 300 }],
  sync: ['request_sync', {}],
  reconnect: ['reconnect', { sessionToken: 't'.repeat(200) }],
  suggest: ['suggest_track', { trackInfo: track }],
  approveSuggestion: ['approve_suggestion', { suggestionId: 's1' }],
  rejectSuggestion: ['reject_suggestion', { suggestionId: 's1' }],
  play: ['playback_action', { action: 'play', trackId: track.id, position: 0, capturedAtServerTime: 1798000000123 }],
  pause: ['playback_action', { action: 'pause', trackId: track.id, position: 61234 }],
  negative: ['playback_action', { action: 'seek', position: -1 }],
  changeTrack: ['playback_action', { action: 'change_track', trackId: track.id, trackInfo: track, queue: [bare, {}], replaceQueue: true }],
};
for (const [name, [type, payload]] of Object.entries(cases)) {
  console.log(name, Buffer.from(encode(type, payload)).toString('hex'));
}
