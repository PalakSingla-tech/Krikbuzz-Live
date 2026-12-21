insert into matches (id, title, team_a, team_b, status, total_overs)
values ('demo', 'India vs Australia - Live Demo', 'India', 'Australia', 'LIVE', 20)
on conflict (id) do nothing;

insert into match_state (match_id)
values ('demo')
on conflict (match_id) do nothing;