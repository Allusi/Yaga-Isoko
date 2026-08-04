-- ==========================================================
-- YAGA ISOKO SUPABASE DATABASE SCHEMA
-- Run this SQL in your Supabase SQL Editor to set up all required tables and policies.
-- ==========================================================

-- 1. USERS TABLE
create table if not exists public.users (
    user_id text primary key,
    name text not null,
    email text unique,
    phone text unique,
    location text,
    bio text,
    avatar_url text,
    account_type text default 'PERSONAL',
    business_name text,
    business_category text,
    business_address text,
    business_hours text,
    verified boolean default false,
    is_onboarded boolean default true,
    created_at timestamp with time zone default timezone('utc'::text, now()) not null
);

alter table public.users enable row level security;
drop policy if exists "Allow all operations on users" on public.users;
drop policy if exists "Allow public select users" on public.users;
drop policy if exists "Allow all operations on users" on public.users;
create policy "Allow all operations on users" on public.users for all using (true) with check (true);


-- 2. CONVERSATIONS TABLE
create table if not exists public.conversations (
    conversationId text primary key,
    participantId text not null,
    participantName text not null,
    participantPhone text not null,
    participantAvatar text default '',
    lastMessage text default '',
    lastMessageTime bigint default 0,
    unreadCount integer default 0,
    isOnline boolean default true,
    lastSeenTimestamp bigint default 0,
    isTyping boolean default false,
    isPinned boolean default false,
    isGroup boolean default false,
    groupTitle text default '',
    groupAvatar text default '',
    groupDescription text default '',
    adminIds text default '',
    memberIds text default '',
    memberCount integer default 1,
    created_at timestamp with time zone default timezone('utc'::text, now()) not null
);

alter table public.conversations enable row level security;
drop policy if exists "Allow all operations on conversations" on public.conversations;
drop policy if exists "Allow public select conversations" on public.conversations;
drop policy if exists "Allow all operations on conversations" on public.conversations;
create policy "Allow all operations on conversations" on public.conversations for all using (true) with check (true);


-- 3. MESSAGES TABLE
create table if not exists public.messages (
    message_id text primary key,
    conversation_id text not null references public.conversations(conversationId) on delete cascade,
    sender_id text not null,
    text text,
    media_url text,
    media_type text default 'NONE',
    timestamp bigint not null,
    status text default 'SENT',
    is_outgoing boolean default false,
    created_at timestamp with time zone default timezone('utc'::text, now()) not null
);

alter table public.messages enable row level security;
drop policy if exists "Allow all operations on messages" on public.messages;
drop policy if exists "Allow public select messages" on public.messages;
drop policy if exists "Allow all operations on messages" on public.messages;
create policy "Allow all operations on messages" on public.messages for all using (true) with check (true);


-- 4. FRIEND REQUESTS TABLE
create table if not exists public.friend_requests (
    request_id text primary key,
    sender_id text not null,
    sender_name text not null,
    sender_phone text not null,
    recipient_phone text not null,
    status text default 'PENDING',
    timestamp bigint not null
);

alter table public.friend_requests enable row level security;
drop policy if exists "Allow all operations on friend_requests" on public.friend_requests;
drop policy if exists "Allow public select friend_requests" on public.friend_requests;
drop policy if exists "Allow all operations on friend_requests" on public.friend_requests;
create policy "Allow all operations on friend_requests" on public.friend_requests for all using (true) with check (true);


-- 5. MARKETPLACE LISTINGS TABLE
create table if not exists public.marketplace_listings (
    listing_id text primary key,
    seller_id text not null,
    seller_name text not null,
    title text not null,
    description text,
    price numeric not null,
    category text not null,
    image_url text,
    location text,
    condition text default 'NEW',
    created_at bigint not null,
    is_available boolean default true
);

alter table public.marketplace_listings enable row level security;
drop policy if exists "Allow all operations on marketplace_listings" on public.marketplace_listings;
drop policy if exists "Allow public select marketplace_listings" on public.marketplace_listings;
drop policy if exists "Allow all operations on marketplace_listings" on public.marketplace_listings;
create policy "Allow all operations on marketplace_listings" on public.marketplace_listings for all using (true) with check (true);


-- 6. STORIES TABLE
create table if not exists public.stories (
    story_id text primary key,
    user_id text not null,
    user_name text not null,
    user_avatar text,
    media_url text,
    caption text,
    timestamp bigint not null,
    expires_at bigint not null,
    is_viewed boolean default false
);

alter table public.stories enable row level security;
drop policy if exists "Allow all operations on stories" on public.stories;
drop policy if exists "Allow public select stories" on public.stories;
drop policy if exists "Allow all operations on stories" on public.stories;
create policy "Allow all operations on stories" on public.stories for all using (true) with check (true);
