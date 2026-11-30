# Sprite API: Hearth parity extras (all need `Authorization: Bearer <device token>`)

Threads (chat history lives on the Sprite; summaries are written by the client model)
- GET    /v1/threads → {threads:[{id,title,summary,pinned,message_count,created_at,updated_at}]}
- POST   /v1/threads {title?} → 201 {thread}
- PUT    /v1/threads/{id} {title?, summary?, pinned?} → {thread}
- DELETE /v1/threads/{id} → {deleted, checkpoint_id}   (undo via POST /v1/timeline/{checkpoint_id}/undo)
- GET    /v1/threads/{id}/messages?limit= → {thread, messages:[{id,role,content,meta,created_at}]}
- POST   /v1/threads/{id}/messages {role:"user"|"assistant", content, meta?:{badge,route,...}} → 201 {message}
  (first user message renames a "New chat" thread)
- GET    /v1/threads/search?q= → {results:[{message_id,thread_id,thread_title,role,snippet,created_at}]}

Skills
- GET    /v1/skills → built-ins (builtin:true; id,title,icon,description,prompt) + custom (builtin:false; same keys plus name, markdown)
- POST   /v1/skills {title|name, description?, prompt|markdown} → 201 {skill, checkpoint_id}
- PUT    /v1/skills/{id} {…same} → {skill, checkpoint_id};  DELETE /v1/skills/{id}

Goals
- GET /v1/goals → {goals:[{id,title,target_date(YYYY-MM-DD|null),progress(0-100),notes,done}]}
- POST /v1/goals {title, target_date?, progress?, notes?} → 201;  PUT /v1/goals/{id} {partial};  DELETE /v1/goals/{id}

Memory: PUT /v1/memory accepts kind: note|profile|person|place|topic|daily (default note); GET returns kind.

Reminders
- GET  /v1/reminders/runs?limit= and /v1/reminders/{id}/runs → {runs:[{id,reminder_id,title,fired_at,delivered,channel}]}
- POST /v1/reminders/{id}/cancel → {cancelled, checkpoint_id}

Feed: POST /v1/feed {topics:[≤4 strings]} → {sections:[{topic, results:[{title,url,snippet,published}]}]}  (Exa search, no model)

Inbox reply: POST /v1/inbox/{message_id}/reply {text, confirmed:true} → {sent}  (409 without confirmed; 403 if mail disabled).
Only a user tap on Send may set confirmed:true.
