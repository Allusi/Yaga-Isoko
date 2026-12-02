-- Supabase Migration Script to align table columns with camelCase DTOs & resolve 400 / 42703 errors
-- Includes full column definitions, RLS (Row Level Security), and Policies.

-- ==========================================
-- 1. PRODUCTS TABLE
-- ==========================================
DO $$ 
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='products' AND column_name='product_id') THEN
        ALTER TABLE products RENAME COLUMN product_id TO "productId";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='products' AND column_name='seller_id') THEN
        ALTER TABLE products RENAME COLUMN seller_id TO "sellerId";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='products' AND column_name='seller_name') THEN
        ALTER TABLE products RENAME COLUMN seller_name TO "sellerName";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='products' AND column_name='seller_avatar') THEN
        ALTER TABLE products RENAME COLUMN seller_avatar TO "sellerAvatar";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='products' AND column_name='stock_count') THEN
        ALTER TABLE products RENAME COLUMN stock_count TO "stockCount";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='products' AND column_name='created_at') THEN
        ALTER TABLE products RENAME COLUMN created_at TO "createdAt";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='products' AND column_name='image_urls') THEN
        ALTER TABLE products RENAME COLUMN image_urls TO "imageUrls";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='products' AND column_name='is_available') THEN
        ALTER TABLE products RENAME COLUMN is_available TO "isAvailable";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='products' AND column_name='is_favorite') THEN
        ALTER TABLE products RENAME COLUMN is_favorite TO "isFavorite";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='products' AND column_name='is_verified_seller') THEN
        ALTER TABLE products RENAME COLUMN is_verified_seller TO "isVerifiedSeller";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='products' AND column_name='review_count') THEN
        ALTER TABLE products RENAME COLUMN review_count TO "reviewCount";
    END IF;
END $$;

-- Ensure all product columns exist with camelCase naming
ALTER TABLE products ADD COLUMN IF NOT EXISTS "productId" TEXT PRIMARY KEY;
ALTER TABLE products ADD COLUMN IF NOT EXISTS "sellerId" TEXT;
ALTER TABLE products ADD COLUMN IF NOT EXISTS "sellerName" TEXT;
ALTER TABLE products ADD COLUMN IF NOT EXISTS "sellerPhone" TEXT;
ALTER TABLE products ADD COLUMN IF NOT EXISTS title TEXT;
ALTER TABLE products ADD COLUMN IF NOT EXISTS description TEXT;
ALTER TABLE products ADD COLUMN IF NOT EXISTS price NUMERIC;
ALTER TABLE products ADD COLUMN IF NOT EXISTS currency TEXT DEFAULT 'BIF';
ALTER TABLE products ADD COLUMN IF NOT EXISTS category TEXT;
ALTER TABLE products ADD COLUMN IF NOT EXISTS "imageUrls" TEXT[];
ALTER TABLE products ADD COLUMN IF NOT EXISTS location TEXT DEFAULT 'Bujumbura';
ALTER TABLE products ADD COLUMN IF NOT EXISTS rating REAL DEFAULT 4.8;
ALTER TABLE products ADD COLUMN IF NOT EXISTS "reviewCount" INTEGER DEFAULT 12;
ALTER TABLE products ADD COLUMN IF NOT EXISTS "createdAt" BIGINT;
ALTER TABLE products ADD COLUMN IF NOT EXISTS "isAvailable" BOOLEAN DEFAULT true;
ALTER TABLE products ADD COLUMN IF NOT EXISTS "isFavorite" BOOLEAN DEFAULT false;
ALTER TABLE products ADD COLUMN IF NOT EXISTS "isVerifiedSeller" BOOLEAN DEFAULT true;
ALTER TABLE products ADD COLUMN IF NOT EXISTS condition TEXT DEFAULT 'Brand New';
ALTER TABLE products ADD COLUMN IF NOT EXISTS "stockCount" INTEGER DEFAULT 8;

-- Enable RLS & Policies for products
ALTER TABLE products ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "Allow public read access on products" ON products;
CREATE POLICY "Allow public read access on products" ON products FOR SELECT USING (true);
DROP POLICY IF EXISTS "Allow public insert/update access on products" ON products;
CREATE POLICY "Allow public insert/update access on products" ON products FOR ALL USING (true) WITH CHECK (true);


-- ==========================================
-- 2. ORDERS TABLE
-- ==========================================
DO $$ 
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='orders' AND column_name='order_id') THEN
        ALTER TABLE orders RENAME COLUMN order_id TO "orderId";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='orders' AND column_name='product_id') THEN
        ALTER TABLE orders RENAME COLUMN product_id TO "productId";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='orders' AND column_name='product_title') THEN
        ALTER TABLE orders RENAME COLUMN product_title TO "productTitle";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='orders' AND column_name='product_price') THEN
        ALTER TABLE orders RENAME COLUMN product_price TO "productPrice";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='orders' AND column_name='buyer_id') THEN
        ALTER TABLE orders RENAME COLUMN buyer_id TO "buyerId";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='orders' AND column_name='buyer_name') THEN
        ALTER TABLE orders RENAME COLUMN buyer_name TO "buyerName";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='orders' AND column_name='buyer_phone') THEN
        ALTER TABLE orders RENAME COLUMN buyer_phone TO "buyerPhone";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='orders' AND column_name='seller_id') THEN
        ALTER TABLE orders RENAME COLUMN seller_id TO "sellerId";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='orders' AND column_name='seller_name') THEN
        ALTER TABLE orders RENAME COLUMN seller_name TO "sellerName";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='orders' AND column_name='delivery_address') THEN
        ALTER TABLE orders RENAME COLUMN delivery_address TO "deliveryAddress";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='orders' AND column_name='payment_method') THEN
        ALTER TABLE orders RENAME COLUMN payment_method TO "paymentMethod";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='orders' AND column_name='created_at') THEN
        ALTER TABLE orders RENAME COLUMN created_at TO "createdAt";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='orders' AND column_name='review_comment') THEN
        ALTER TABLE orders RENAME COLUMN review_comment TO "reviewComment";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='orders' AND column_name='seller_response') THEN
        ALTER TABLE orders RENAME COLUMN seller_response TO "sellerResponse";
    END IF;
END $$;

-- Ensure all order columns exist with camelCase naming
ALTER TABLE orders ADD COLUMN IF NOT EXISTS "orderId" TEXT PRIMARY KEY;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS "productId" TEXT;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS "productTitle" TEXT;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS "productPrice" NUMERIC;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS "buyerId" TEXT;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS "buyerName" TEXT;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS "buyerPhone" TEXT;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS "sellerId" TEXT;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS "sellerName" TEXT;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS quantity INTEGER DEFAULT 1;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS "deliveryAddress" TEXT;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS "paymentMethod" TEXT;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS notes TEXT;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS status TEXT DEFAULT 'PENDING';
ALTER TABLE orders ADD COLUMN IF NOT EXISTS "createdAt" BIGINT;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS rating INTEGER;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS "reviewComment" TEXT;
ALTER TABLE orders ADD COLUMN IF NOT EXISTS "sellerResponse" TEXT;

-- Enable RLS & Policies for orders
ALTER TABLE orders ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "Allow public read access on orders" ON orders;
CREATE POLICY "Allow public read access on orders" ON orders FOR SELECT USING (true);
DROP POLICY IF EXISTS "Allow public insert/update access on orders" ON orders;
CREATE POLICY "Allow public insert/update access on orders" ON orders FOR ALL USING (true) WITH CHECK (true);


-- ==========================================
-- 3. USER_WISHLIST TABLE
-- ==========================================
DO $$ 
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='user_wishlist' AND column_name='user_id') THEN
        ALTER TABLE user_wishlist RENAME COLUMN user_id TO "userId";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='user_wishlist' AND column_name='product_id') THEN
        ALTER TABLE user_wishlist RENAME COLUMN product_id TO "productId";
    END IF;
    IF EXISTS (SELECT 1 FROM information_schema.columns WHERE table_name='user_wishlist' AND column_name='added_at') THEN
        ALTER TABLE user_wishlist RENAME COLUMN added_at TO "addedAt";
    END IF;
END $$;

ALTER TABLE user_wishlist ADD COLUMN IF NOT EXISTS "userId" TEXT;
ALTER TABLE user_wishlist ADD COLUMN IF NOT EXISTS "productId" TEXT;
ALTER TABLE user_wishlist ADD COLUMN IF NOT EXISTS "addedAt" BIGINT;

-- Enable RLS & Policies for user_wishlist
ALTER TABLE user_wishlist ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "Allow public read access on user_wishlist" ON user_wishlist;
CREATE POLICY "Allow public read access on user_wishlist" ON user_wishlist FOR SELECT USING (true);
DROP POLICY IF EXISTS "Allow public insert/update/delete access on user_wishlist" ON user_wishlist;
CREATE POLICY "Allow public insert/update/delete access on user_wishlist" ON user_wishlist FOR ALL USING (true) WITH CHECK (true);


-- ==========================================
-- 4. NEGOTIATIONS TABLE
-- ==========================================
CREATE TABLE IF NOT EXISTS public.negotiations (
    "id" TEXT PRIMARY KEY,
    "negotiationId" TEXT,
    "negotiation_id" TEXT,
    "productId" TEXT,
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

-- Enable RLS & Policies for negotiations
ALTER TABLE negotiations ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "Allow public read access on negotiations" ON negotiations;
CREATE POLICY "Allow public read access on negotiations" ON negotiations FOR SELECT USING (true);
DROP POLICY IF EXISTS "Allow public insert/update access on negotiations" ON negotiations;
CREATE POLICY "Allow public insert/update access on negotiations" ON negotiations FOR ALL USING (true) WITH CHECK (true);

