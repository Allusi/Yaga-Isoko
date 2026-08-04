-- ========================================================
-- Yaga Isoko Burundi - Supabase Database & Storage Setup
-- ========================================================

-- 1. EXTENSIONS
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- 2. TABLES SCHEMA

-- Users Table
CREATE TABLE IF NOT EXISTS public.users (
    "userId" TEXT PRIMARY KEY,
    "name" TEXT NOT NULL,
    "email" TEXT UNIQUE,
    "phone" TEXT,
    "location" TEXT DEFAULT 'Bujumbura, Burundi',
    "bio" TEXT DEFAULT 'Hey there! I am using Yaga Isoko Burundi.',
    "avatarUrl" TEXT,
    "accountType" TEXT DEFAULT 'PERSONAL', -- PERSONAL or BUSINESS
    "businessName" TEXT DEFAULT '',
    "businessCategory" TEXT DEFAULT '',
    "businessAddress" TEXT DEFAULT '',
    "businessHours" TEXT DEFAULT '',
    "verified" BOOLEAN DEFAULT false,
    "created_at" TIMESTAMPTZ DEFAULT NOW(),
    "updated_at" TIMESTAMPTZ DEFAULT NOW()
);

-- Conversations Table
CREATE TABLE IF NOT EXISTS public.conversations (
    "conversationId" TEXT PRIMARY KEY,
    "participantId" TEXT NOT NULL,
    "participantName" TEXT NOT NULL,
    "participantPhone" TEXT,
    "participantAvatar" TEXT,
    "lastMessage" TEXT DEFAULT '',
    "lastMessageTime" BIGINT DEFAULT 0,
    "unreadCount" INT DEFAULT 0,
    "isOnline" BOOLEAN DEFAULT false,
    "isPinned" BOOLEAN DEFAULT false,
    "isArchived" BOOLEAN DEFAULT false,
    "isGroup" BOOLEAN DEFAULT false,
    "groupTitle" TEXT DEFAULT '',
    "groupAvatar" TEXT DEFAULT '',
    "groupDescription" TEXT DEFAULT '',
    "adminIds" TEXT DEFAULT '',
    "memberIds" TEXT DEFAULT '',
    "memberCount" INT DEFAULT 1,
    "created_at" TIMESTAMPTZ DEFAULT NOW()
);

-- Messages Table
CREATE TABLE IF NOT EXISTS public.messages (
    "messageId" TEXT PRIMARY KEY,
    "conversationId" TEXT NOT NULL REFERENCES public.conversations("conversationId") ON DELETE CASCADE,
    "senderId" TEXT NOT NULL,
    "text" TEXT NOT NULL,
    "mediaUrl" TEXT DEFAULT '',
    "mediaType" TEXT DEFAULT 'NONE', -- NONE, IMAGE, DOCUMENT, VOICE
    "timestamp" BIGINT NOT NULL,
    "status" TEXT DEFAULT 'SENT', -- SENT, DELIVERED, READ
    "created_at" TIMESTAMPTZ DEFAULT NOW()
);

-- Friend Requests Table
CREATE TABLE IF NOT EXISTS public.friend_requests (
    "requestId" TEXT PRIMARY KEY,
    "senderId" TEXT NOT NULL,
    "senderName" TEXT NOT NULL,
    "senderPhone" TEXT NOT NULL,
    "status" TEXT DEFAULT 'PENDING', -- PENDING, ACCEPTED, REJECTED
    "timestamp" BIGINT NOT NULL,
    "created_at" TIMESTAMPTZ DEFAULT NOW()
);

-- Products (Isoko Marketplace) Table
CREATE TABLE IF NOT EXISTS public.products (
    "productId" TEXT PRIMARY KEY,
    "sellerId" TEXT NOT NULL REFERENCES public.users("userId") ON DELETE CASCADE,
    "sellerName" TEXT NOT NULL,
    "sellerPhone" TEXT NOT NULL,
    "title" TEXT NOT NULL,
    "description" TEXT NOT NULL,
    "price" DECIMAL(12,2) NOT NULL,
    "currency" TEXT DEFAULT 'BIF',
    "category" TEXT NOT NULL,
    "imageUrl" TEXT DEFAULT '',
    "location" TEXT DEFAULT 'Bujumbura',
    "rating" FLOAT DEFAULT 5.0,
    "reviewCount" INT DEFAULT 0,
    "createdAt" BIGINT NOT NULL,
    "created_at" TIMESTAMPTZ DEFAULT NOW()
);

-- Stories / Status Updates Table
CREATE TABLE IF NOT EXISTS public.stories (
    "storyId" TEXT PRIMARY KEY,
    "userId" TEXT NOT NULL REFERENCES public.users("userId") ON DELETE CASCADE,
    "userName" TEXT NOT NULL,
    "userAvatar" TEXT DEFAULT '',
    "mediaUrl" TEXT NOT NULL,
    "caption" TEXT DEFAULT '',
    "timestamp" BIGINT NOT NULL,
    "created_at" TIMESTAMPTZ DEFAULT NOW()
);

-- Marketplace Orders Table
CREATE TABLE IF NOT EXISTS public.orders (
    "orderId" TEXT PRIMARY KEY,
    "buyerId" TEXT NOT NULL,
    "sellerId" TEXT NOT NULL,
    "productId" TEXT NOT NULL REFERENCES public.products("productId") ON DELETE CASCADE,
    "productTitle" TEXT NOT NULL,
    "price" DECIMAL(12,2) NOT NULL,
    "currency" TEXT DEFAULT 'BIF',
    "status" TEXT DEFAULT 'PENDING', -- PENDING, CONFIRMED, SHIPPED, DELIVERED, CANCELLED
    "timestamp" BIGINT NOT NULL,
    "created_at" TIMESTAMPTZ DEFAULT NOW()
);

-- 3. INDEXES FOR PERFORMANCE
CREATE INDEX IF NOT EXISTS idx_messages_conversation ON public.messages("conversationId");
CREATE INDEX IF NOT EXISTS idx_messages_timestamp ON public.messages("timestamp");
CREATE INDEX IF NOT EXISTS idx_products_category ON public.products("category");
CREATE INDEX IF NOT EXISTS idx_products_location ON public.products("location");
CREATE INDEX IF NOT EXISTS idx_users_email ON public.users("email");
CREATE INDEX IF NOT EXISTS idx_users_phone ON public.users("phone");

-- 4. ROW LEVEL SECURITY (RLS)
ALTER TABLE public.users ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.conversations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.friend_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.products ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.stories ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.orders ENABLE ROW LEVEL SECURITY;

-- Allow read & write access for authenticated & anon clients (development & sync mode)
DROP POLICY IF EXISTS "Allow public select users" ON public.users;
CREATE POLICY "Allow public select users" ON public.users FOR SELECT USING (true);
DROP POLICY IF EXISTS "Allow public insert users" ON public.users;
CREATE POLICY "Allow public insert users" ON public.users FOR INSERT WITH CHECK (true);
DROP POLICY IF EXISTS "Allow public update users" ON public.users;
CREATE POLICY "Allow public update users" ON public.users FOR UPDATE USING (true);

DROP POLICY IF EXISTS "Allow public select messages" ON public.messages;
CREATE POLICY "Allow public select messages" ON public.messages FOR SELECT USING (true);
DROP POLICY IF EXISTS "Allow public insert messages" ON public.messages;
CREATE POLICY "Allow public insert messages" ON public.messages FOR INSERT WITH CHECK (true);

DROP POLICY IF EXISTS "Allow public select conversations" ON public.conversations;
CREATE POLICY "Allow public select conversations" ON public.conversations FOR SELECT USING (true);
DROP POLICY IF EXISTS "Allow public insert conversations" ON public.conversations;
CREATE POLICY "Allow public insert conversations" ON public.conversations FOR INSERT WITH CHECK (true);
DROP POLICY IF EXISTS "Allow public update conversations" ON public.conversations;
CREATE POLICY "Allow public update conversations" ON public.conversations FOR UPDATE USING (true);

DROP POLICY IF EXISTS "Allow public select friend_requests" ON public.friend_requests;
CREATE POLICY "Allow public select friend_requests" ON public.friend_requests FOR SELECT USING (true);
DROP POLICY IF EXISTS "Allow public insert friend_requests" ON public.friend_requests;
CREATE POLICY "Allow public insert friend_requests" ON public.friend_requests FOR INSERT WITH CHECK (true);

DROP POLICY IF EXISTS "Allow public select products" ON public.products;
CREATE POLICY "Allow public select products" ON public.products FOR SELECT USING (true);
DROP POLICY IF EXISTS "Allow public insert products" ON public.products;
CREATE POLICY "Allow public insert products" ON public.products FOR INSERT WITH CHECK (true);

DROP POLICY IF EXISTS "Allow public select stories" ON public.stories;
CREATE POLICY "Allow public select stories" ON public.stories FOR SELECT USING (true);
DROP POLICY IF EXISTS "Allow public insert stories" ON public.stories;
CREATE POLICY "Allow public insert stories" ON public.stories FOR INSERT WITH CHECK (true);

DROP POLICY IF EXISTS "Allow public select orders" ON public.orders;
CREATE POLICY "Allow public select orders" ON public.orders FOR SELECT USING (true);
DROP POLICY IF EXISTS "Allow public insert orders" ON public.orders;
CREATE POLICY "Allow public insert orders" ON public.orders FOR INSERT WITH CHECK (true);
DROP POLICY IF EXISTS "Allow public update orders" ON public.orders;
CREATE POLICY "Allow public update orders" ON public.orders FOR UPDATE USING (true);

-- 5. SUPABASE STORAGE BUCKETS SETUP

-- Create buckets for media uploads, product images, and profile avatars
INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES 
    ('media_uploads', 'media_uploads', true, 52428800, ARRAY['image/png', 'image/jpeg', 'image/webp', 'audio/mp4', 'application/pdf']),
    ('product_images', 'product_images', true, 20971520, ARRAY['image/png', 'image/jpeg', 'image/webp']),
    ('avatars', 'avatars', true, 10485760, ARRAY['image/png', 'image/jpeg', 'image/webp'])
ON CONFLICT (id) DO NOTHING;

-- Storage Policies for Public Access
DROP POLICY IF EXISTS "Public Read Access for Media Uploads" ON storage.objects;
CREATE POLICY "Public Read Access for Media Uploads" ON storage.objects FOR SELECT USING (bucket_id = 'media_uploads');
DROP POLICY IF EXISTS "Public Upload Access for Media Uploads" ON storage.objects;
CREATE POLICY "Public Upload Access for Media Uploads" ON storage.objects FOR INSERT WITH CHECK (bucket_id = 'media_uploads');

DROP POLICY IF EXISTS "Public Read Access for Product Images" ON storage.objects;
CREATE POLICY "Public Read Access for Product Images" ON storage.objects FOR SELECT USING (bucket_id = 'product_images');
DROP POLICY IF EXISTS "Public Upload Access for Product Images" ON storage.objects;
CREATE POLICY "Public Upload Access for Product Images" ON storage.objects FOR INSERT WITH CHECK (bucket_id = 'product_images');

DROP POLICY IF EXISTS "Public Read Access for Avatars" ON storage.objects;
CREATE POLICY "Public Read Access for Avatars" ON storage.objects FOR SELECT USING (bucket_id = 'avatars');
DROP POLICY IF EXISTS "Public Upload Access for Avatars" ON storage.objects;
CREATE POLICY "Public Upload Access for Avatars" ON storage.objects FOR INSERT WITH CHECK (bucket_id = 'avatars');
