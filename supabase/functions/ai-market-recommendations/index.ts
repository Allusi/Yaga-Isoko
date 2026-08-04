// Supabase Edge Function: ai-market-recommendations
// Provides smart recommendations for Burundi marketplace based on location & user preferences

import { serve } from "https://deno.land/std@0.168.0/http/server.ts"

const corsHeaders = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Headers': 'authorization, x-client-info, apikey, content-type',
}

serve(async (req) => {
  if (req.method === 'OPTIONS') {
    return new Response('ok', { headers: corsHeaders })
  }

  try {
    const { location = "Bujumbura", category = "All" } = await req.json()

    console.log(`[Edge Function] Market Recommendations query for location: ${location}, category: ${category}`)

    const recommendations = [
      {
        title: "Single-Origin Burundi Specialty Coffee Beans (1kg)",
        category: "Food & Grocery",
        price: 35000,
        currency: "BIF",
        location: "Kayanza / Bujumbura Delivery",
        reason: "Trending near your area in " + location
      },
      {
        title: "Apple MacBook Pro M3 14-inch (16GB, 512GB)",
        category: "Electronics",
        price: 3500000,
        currency: "BIF",
        location: "Rohero, Bujumbura",
        reason: "Top rated electronics listing"
      },
      {
        title: "Handwoven Traditional Intshingishi Basket",
        category: "Fashion & Crafts",
        price: 65000,
        currency: "BIF",
        location: "Kiriri, Bujumbura",
        reason: "Featured Burundian Artisan product"
      }
    ]

    return new Response(JSON.stringify({ success: true, recommendations }), {
      headers: { ...corsHeaders, 'Content-Type': 'application/json' },
      status: 200,
    })
  } catch (error) {
    return new Response(JSON.stringify({ success: false, error: error.message }), {
      headers: { ...corsHeaders, 'Content-Type': 'application/json' },
      status: 400,
    })
  }
})
