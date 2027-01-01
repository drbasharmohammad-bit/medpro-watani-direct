// MedArena Nakama authoritative match: Cell Defender co-op (2 players).
// Free self-hosted Nakama (Apache-2.0). No paid services.
var OP_INPUT = 1;
var OP_STATE = 2;

function matchInit(ctx, logger, nk, params) {
  return {
    state: { players: {}, started: Date.now(), tick: 0 },
    tickRate: 10,
    label: JSON.stringify({ game: "cell_defender", mode: "coop2" })
  };
}
function matchJoinAttempt(ctx, logger, nk, dispatcher, tick, state, presence, metadata) {
  var count = Object.keys(state.players).length;
  return { state: state, accept: count < 2, rejectMessage: count < 2 ? "" : "Match full" };
}
function matchJoin(ctx, logger, nk, dispatcher, tick, state, presences) {
  presences.forEach(function (p) {
    state.players[p.userId] = { id: p.userId, username: p.username, x: 0, z: 7, char: 0, score: 0, hp: 100 };
    logger.info("MedArena player joined: " + p.userId);
  });
  return { state: state };
}
function matchLeave(ctx, logger, nk, dispatcher, tick, state, presences) {
  presences.forEach(function (p) { delete state.players[p.userId]; });
  return { state: state };
}
function matchLoop(ctx, logger, nk, dispatcher, tick, state, messages) {
  state.tick = tick;
  messages.forEach(function (m) {
    if (m.opCode !== OP_INPUT) return;
    try {
      var data = JSON.parse(m.data);
      var p = state.players[m.sender.userId];
      if (!p) return;
      // Server clamps movement to the arena: client intent, server truth.
      p.x = Math.max(-15, Math.min(15, Number(data.x) || 0));
      p.z = Math.max(-15, Math.min(15, Number(data.z) || 0));
      p.char = Math.max(0, Math.min(7, Number(data.char) || 0));
      p.score = Math.max(0, Math.min(100000, Number(data.score) || 0));
      p.hp = Math.max(0, Math.min(100, Number(data.hp) || 0));
    } catch (e) {
      logger.warn("Bad input from " + m.sender.userId + ": " + e);
    }
  });
  var players = Object.keys(state.players).map(function (k) { return state.players[k]; });
  dispatcher.broadcastMessage(OP_STATE, JSON.stringify({ tick: tick, players: players }), null, null, false);
  if (players.length === 0 && tick > 50) return null;
  return { state: state };
}
function matchTerminate(ctx, logger, nk, dispatcher, tick, state, graceSeconds) {
  dispatcher.broadcastMessage(OP_STATE, JSON.stringify({ tick: tick, players: [], ended: true }), null, null, true);
  return { state: state };
}
function matchSignal(ctx, logger, nk, dispatcher, tick, state, data) {
  return { state: state, data: data };
}
function matchmakerMatched(ctx, logger, nk, entries) {
  logger.info("MedArena matchmaker matched " + entries.length + " players");
  return nk.matchCreate("cell_defender", {});
}
function rpcCreateMatch(ctx, logger, nk, payload) {
  var matchId = nk.matchCreate("cell_defender", {});
  return JSON.stringify({ matchId: matchId });
}
function InitModule(ctx, logger, nk, initializer) {
  initializer.registerMatch("cell_defender", {
    matchInit: matchInit,
    matchJoinAttempt: matchJoinAttempt,
    matchJoin: matchJoin,
    matchLeave: matchLeave,
    matchLoop: matchLoop,
    matchTerminate: matchTerminate,
    matchSignal: matchSignal
  });
  initializer.registerMatchmakerMatched(matchmakerMatched);
  initializer.registerRpc("create_match", rpcCreateMatch);
  initializer.registerRpc("profile_set", rpcProfileSet);
  initializer.registerRpc("profile_get", rpcProfileGet);
  try {
    nk.leaderboardCreate("cell_defender", false, "desc", "best", "", {});
  } catch (e) {
    logger.info("Leaderboard cell_defender already exists or pending: " + e);
  }
  logger.info("MedArena Nakama module loaded");
}

// Profile storage with privacy split: private object permission 1 (owner
// only: name, age, country, year, points, achievements). Public object
// permission 2 (any player: nickname, character, level only). No chat.
function rpcProfileSet(ctx, logger, nk, payload) {
  var data = {};
  try { data = JSON.parse(payload || "{}"); } catch (e) { return JSON.stringify({ ok: false }); }
  var priv = data.private || {};
  var pub = data.public || {};
  var cleanPriv = {
    name: String(priv.name || "").slice(0, 60),
    nickname: String(priv.nickname || "").slice(0, 32),
    age: Math.max(0, Math.min(120, Number(priv.age) || 0)),
    year: Math.max(1, Math.min(5, Number(priv.year) || 1)),
    country: String(priv.country || "").slice(0, 60),
    lang: priv.lang === "ar" ? "ar" : "en",
    char: Math.max(0, Math.min(7, Number(priv.char) || 0)),
    points: Math.max(0, Number(priv.points) || 0),
    games: Math.max(0, Number(priv.games) || 0),
    achievements: Array.isArray(priv.achievements) ? priv.achievements.slice(0, 50) : []
  };
  var cleanPub = {
    nickname: String(pub.nickname || "").slice(0, 32),
    char: Math.max(0, Math.min(7, Number(pub.char) || 0)),
    level: Math.max(1, Number(pub.level) || 1)
  };
  nk.storageWrite([
    { collection: "profile", key: "private", userId: ctx.userId, value: cleanPriv, permissionRead: 1, permissionWrite: 1 },
    { collection: "profile", key: "public", userId: ctx.userId, value: cleanPub, permissionRead: 2, permissionWrite: 1 }
  ]);
  return JSON.stringify({ ok: true });
}
function rpcProfileGet(ctx, logger, nk, payload) {
  var objs = nk.storageRead([{ collection: "profile", key: "private", userId: ctx.userId }]);
  if (!objs || objs.length === 0) return JSON.stringify({});
  return JSON.stringify(objs[0].value || {});
}
