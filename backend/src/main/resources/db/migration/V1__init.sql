create table users (
    id uuid primary key default gen_random_uuid(),
    email varchar(255) unique not null,
    password_hash varchar(255) not null,
    name varchar(100) not null,
    role varchar(20) not null default 'FAN',
    created_at timestamptz not null default now()
);

create table matches (
    id varchar(50) primary key,
    title varchar(150) not null,
    team_a varchar(50) not null,
    team_b varchar(50) not null,
    status varchar(20) not null default 'LIVE',
    total_overs int not null default 20,
    created_at timestamptz not null default now()
);

create table match_state (
    match_id varchar(50) primary key references matches(id) on delete cascade,
    match_run int not null default 1,
    innings int not null default 1,
    runs int not null default 0,
    wickets int not null default 0,
    legal_balls int not null default 0,
    last_seq bigint not null default 0,
    target int,
    updated_at timestamptz not null default now()
);

create table balls (
    id bigserial primary key,
    match_id varchar(50) not null references matches(id) on delete cascade,
    match_run int not null default 1,
    seq bigint not null,
    innings int not null,
    over_number int not null,
    ball_in_over int not null,
    batsman varchar(100) not null,
    bowler varchar(100) not null,
    runs int not null default 0,
    is_legal boolean not null default true,
    extra_type varchar(20),
    is_wicket boolean not null default false,
    wicket_type varchar(50),
    commentary text,
    created_at timestamptz not null default now(),
    unique (match_id, seq)
);

create index idx_balls_match_run_innings_over on balls(match_id, match_run, innings, over_number);

create table predictions (
    id bigserial primary key,
    match_id varchar(50) not null references matches(id) on delete cascade,
    match_run int not null default 1,
    user_id uuid not null references users(id) on delete cascade,
    innings int not null,
    over_number int not null,
    bucket varchar(10) not null,
    points_awarded int,
    scored boolean not null default false,
    created_at timestamptz not null default now(),
    unique (match_id, match_run, user_id, innings, over_number)
);

create index idx_predictions_match on predictions(match_id, match_run);
create index idx_predictions_over on predictions(match_id, match_run, innings, over_number, scored);

create table chat_messages (
    id bigserial primary key,
    match_id varchar(50) not null references matches(id) on delete cascade,
    user_id uuid not null references users(id) on delete cascade,
    user_name varchar(100) not null,
    text varchar(500) not null,
    created_at timestamptz not null default now()
);

create index idx_chat_match_created on chat_messages(match_id, created_at desc);

create table innings_summaries (
    id bigserial primary key,
    match_id varchar(50) not null references matches(id) on delete cascade,
    match_run int not null default 1,
    innings int not null,
    summary text not null,
    created_at timestamptz not null default now(),
    unique (match_id, match_run, innings)
);