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
    "stockCount" INT DEFAULT 1,
    "isAvailable" BOOLEAN DEFAULT true,
    "isVerifiedSeller" BOOLEAN DEFAULT true,
    "condition" TEXT DEFAULT 'Brand New',
    "createdAt" BIGINT NOT NULL,
    "created_at" TIMESTAMPTZ DEFAULT NOW()
);

-- Safe migration for existing products deployments
ALTER TABLE public.products ADD COLUMN IF NOT EXISTS "stockCount" INT DEFAULT 1;
ALTER TABLE public.products ADD COLUMN IF NOT EXISTS "isAvailable" BOOLEAN DEFAULT true;
ALTER TABLE public.products ADD COLUMN IF NOT EXISTS "isVerifiedSeller" BOOLEAN DEFAULT true;
ALTER TABLE public.products ADD COLUMN IF NOT EXISTS "condition" TEXT DEFAULT 'Brand New';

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
    "quantity" INT DEFAULT 1,
    "deliveryAddress" TEXT DEFAULT '',
    "paymentMethod" TEXT DEFAULT 'Pay on Delivery (COD)',
    "paymentStatus" TEXT DEFAULT 'UNPAID', -- UNPAID, PENDING_COD, SUBMITTED, AUTHORIZED, PAID, FAILED
    "paymentReference" TEXT DEFAULT '',
    "notes" TEXT DEFAULT '',
    "status" TEXT DEFAULT 'PENDING', -- PENDING, CONFIRMED, SHIPPED, DELIVERED, CANCELLED
    "timestamp" BIGINT NOT NULL,
    "created_at" TIMESTAMPTZ DEFAULT NOW()
);

-- Safe migration for existing orders deployments
ALTER TABLE public.orders ADD COLUMN IF NOT EXISTS "quantity" INT DEFAULT 1;
ALTER TABLE public.orders ADD COLUMN IF NOT EXISTS "deliveryAddress" TEXT DEFAULT '';
ALTER TABLE public.orders ADD COLUMN IF NOT EXISTS "paymentMethod" TEXT DEFAULT 'Pay on Delivery (COD)';
ALTER TABLE public.orders ADD COLUMN IF NOT EXISTS "paymentStatus" TEXT DEFAULT 'UNPAID';
ALTER TABLE public.orders ADD COLUMN IF NOT EXISTS "paymentReference" TEXT DEFAULT '';
ALTER TABLE public.orders ADD COLUMN IF NOT EXISTS "notes" TEXT DEFAULT '';

-- Marketplace Payments Audit & Gateway Ledger Table
CREATE TABLE IF NOT EXISTS public.payments (
    "paymentId" TEXT PRIMARY KEY,
    "orderId" TEXT NOT NULL REFERENCES public.orders("orderId") ON DELETE CASCADE,
    "buyerId" TEXT NOT NULL,
    "sellerId" TEXT NOT NULL,
    "provider" TEXT NOT NULL, -- COD, LUMICASH, ECOCASH, CARD, BCB
    "payerPhone" TEXT DEFAULT '',
    "amount" DECIMAL(12,2) NOT NULL,
    "currency" TEXT DEFAULT 'BIF',
    "status" TEXT NOT NULL, -- PENDING_COD, SUBMITTED, AUTHORIZED, PAID, FAILED
    "transactionRef" TEXT DEFAULT '',
    "gatewayResponse" JSONB DEFAULT '{}'::jsonb,
    "created_at" TIMESTAMPTZ DEFAULT NOW(),
    "updated_at" TIMESTAMPTZ DEFAULT NOW()
);

-- Marketplace Negotiations Table
CREATE TABLE IF NOT EXISTS public.negotiations (
    "id" TEXT PRIMARY KEY,
    "negotiationId" TEXT,
    "negotiation_id" TEXT,
    "productId" TEXT REFERENCES public.products("productId") ON DELETE CASCADE,
    "product_id" TEXT,
    "productTitle" TEXT,
    "product_title" TEXT,
    "productPrice" DECIMAL(12,2),
    "product_price" DECIMAL(12,2),
    "buyerId" TEXT,
    "buyer_id" TEXT,
    "buyerName" TEXT,
    "buyer_name" TEXT,
    "sellerId" TEXT,
    "seller_id" TEXT,
    "sellerName" TEXT,
    "seller_name" TEXT,
    "bidPrice" DECIMAL(12,2),
    "bid_price" DECIMAL(12,2),
    "bid_amount" DECIMAL(12,2), -- Alias as requested by user
    "status" TEXT DEFAULT 'PENDING', -- PENDING, ACCEPTED, DECLINED, ORDER_CONFIRMED, COMPLETED
    "createdAt" BIGINT,
    "created_at" TIMESTAMPTZ DEFAULT NOW()
);

-- 3. INDEXES FOR PERFORMANCE
CREATE INDEX IF NOT EXISTS idx_messages_conversation ON public.messages("conversationId");
CREATE INDEX IF NOT EXISTS idx_messages_timestamp ON public.messages("timestamp");
CREATE INDEX IF NOT EXISTS idx_products_category ON public.products("category");
CREATE INDEX IF NOT EXISTS idx_products_location ON public.products("location");
CREATE INDEX IF NOT EXISTS idx_users_email ON public.users("email");
CREATE INDEX IF NOT EXISTS idx_users_phone ON public.users("phone");
CREATE INDEX IF NOT EXISTS idx_payments_order ON public.payments("orderId");

-- 4. ROW LEVEL SECURITY (RLS)
ALTER TABLE public.users ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.conversations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.friend_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.products ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.stories ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.orders ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.payments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.negotiations ENABLE ROW LEVEL SECURITY;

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
DROP POLICY IF EXISTS "Allow authenticated update products" ON public.products;
CREATE POLICY "Allow authenticated update products" ON public.products FOR UPDATE USING (true);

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

-- Payments ledger: only buyer or seller can read; writes occur strictly via service_role in process-checkout-payment Edge Function
DROP POLICY IF EXISTS "Buyer or seller select payments" ON public.payments;
CREATE POLICY "Buyer or seller select payments" ON public.payments
    FOR SELECT USING (auth.uid()::text = "buyerId" OR auth.uid()::text = "sellerId");

-- Negotiations policies
DROP POLICY IF EXISTS "Allow public select negotiations" ON public.negotiations;
CREATE POLICY "Allow public select negotiations" ON public.negotiations FOR SELECT USING (true);
DROP POLICY IF EXISTS "Allow public insert negotiations" ON public.negotiations;
CREATE POLICY "Allow public insert negotiations" ON public.negotiations FOR INSERT WITH CHECK (true);
DROP POLICY IF EXISTS "Allow public update negotiations" ON public.negotiations;
CREATE POLICY "Allow public update negotiations" ON public.negotiations FOR UPDATE USING (true);

-- 5. SUPABASE STORAGE BUCKETS SETUP

-- Create buckets for media uploads, product images, and profile avatars
INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES 
    ('media_uploads', 'media_uploads', true, 104857600, NULL),
    ('product_images', 'product_images', true, 20971520, ARRAY['image/png', 'image/jpeg', 'image/webp']),
    ('avatars', 'avatars', true, 10485760, ARRAY['image/png', 'image/jpeg', 'image/webp'])
ON CONFLICT (id) DO UPDATE SET
    public = EXCLUDED.public,
    file_size_limit = EXCLUDED.file_size_limit,
    allowed_mime_types = EXCLUDED.allowed_mime_types;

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
