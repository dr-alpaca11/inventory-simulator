/**
 * 「买什么」Cloudflare Worker + KV 免费多人云端同步脚本（单文件直接粘贴部署）
 * 绑定 KV Namespace 变量名：FAMILY_KV
 */
function mergeStates(remote, incoming) {
  const clearedAt = Math.max(remote.clearedAt || 0, incoming.clearedAt || 0);

  const itemMap = new Map();
  for (const list of [remote.items || [], incoming.items || []]) {
    for (const it of list) {
      if (!it.id) continue;
      const upd = Math.max(it.updatedAt || 0, it.boughtUpdatedAt || 0);
      if (upd < clearedAt) continue;
      const prev = itemMap.get(it.id);
      if (!prev) {
        itemMap.set(it.id, { ...it });
      } else {
        const merged = { ...prev };
        if ((it.updatedAt || 0) >= (prev.updatedAt || 0)) {
          Object.assign(merged, {
            name: it.name, qty: it.qty, unit: it.unit,
            addedBy: it.addedBy, deleted: it.deleted, updatedAt: it.updatedAt,
          });
        }
        if ((it.boughtUpdatedAt || 0) >= (prev.boughtUpdatedAt || 0)) {
          merged.bought = it.bought;
          merged.boughtBy = it.boughtBy;
          merged.boughtUpdatedAt = it.boughtUpdatedAt;
        }
        itemMap.set(it.id, merged);
      }
    }
  }

  const seenLogs = new Set();
  const logs = [];
  for (const l of [...(incoming.logs || []), ...(remote.logs || [])]) {
    const sig = `${l.ts}|${l.text}`;
    if (!seenLogs.has(sig) && l.text) { seenLogs.add(sig); logs.push(l); }
  }
  logs.sort((a, b) => (b.ts || 0) - (a.ts || 0));

  return {
    version: Math.max(remote.version || 0, incoming.version || 0) + 1,
    updatedAt: Date.now(),
    clearedAt,
    items: Array.from(itemMap.values()),
    logs: logs.slice(0, 40),
  };
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const headers = {
      'Content-Type': 'application/json; charset=utf-8',
      'Access-Control-Allow-Origin': '*',
      'Access-Control-Allow-Methods': 'GET, PUT, OPTIONS',
      'Access-Control-Allow-Headers': 'Content-Type',
    };
    if (request.method === 'OPTIONS') return new Response(null, { status: 204, headers });
    if (url.pathname === '/health') return new Response(JSON.stringify({ ok: true, service: 'maishenme-worker-v3' }), { headers });

    const m = url.pathname.match(/^\/room\/([A-Za-z0-9_-]{6,64})$/);
    if (!m) return new Response(JSON.stringify({ error: 'invalid path' }), { status: 404, headers });
    const key = `room:${m[1]}`;

    if (request.method === 'GET') {
      const raw = await env.FAMILY_KV.get(key);
      const data = raw ? JSON.parse(raw) : { version: 0, updatedAt: 0, clearedAt: 0, items: [], logs: [] };
      return new Response(JSON.stringify(data), { headers });
    }
    if (request.method === 'PUT') {
      const incoming = await request.json();
      const raw = await env.FAMILY_KV.get(key);
      const remote = raw ? JSON.parse(raw) : { version: 0, updatedAt: 0, clearedAt: 0, items: [], logs: [] };
      const merged = mergeStates(remote, incoming);
      await env.FAMILY_KV.put(key, JSON.stringify(merged));
      return new Response(JSON.stringify(merged), { headers });
    }
    return new Response(JSON.stringify({ error: 'method not allowed' }), { status: 405, headers });
  },
};
