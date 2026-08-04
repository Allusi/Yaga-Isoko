// Supabase Edge Function: send-chat-notification
// Triggered on new message or friend request insertion to handle real-time push notification delivery

import { serve } from "https://deno.land/std@0.168.0/http/server.ts"

const corsHeaders = {
  'Access-Control-Allow-Origin': '*',
  'Access-Control-Allow-Headers': 'authorization, x-client-info, apikey, content-type',
}

serve(async (req) => {
  // Handle CORS preflight
  if (req.method === 'OPTIONS') {
    return new Response('ok', { headers: corsHeaders })
  }

  try {
    const { record, type = 'chat_message' } = await req.json()

    console.log(`[Edge Function] Received notification request for type: ${type}`, record)

    let notificationTitle = "New Notification"
    let notificationBody = "You have a new update in Yaga Isoko Burundi."

    if (type === 'chat_message') {
      notificationTitle = `Message from ${record.senderId || 'User'}`
      notificationBody = record.text || "Sent a media attachment"
    } else if (type === 'friend_request') {
      notificationTitle = "New Connection Request"
      notificationBody = `${record.senderName || 'A user'} wants to connect on Yaga Isoko.`
    }

    // Send Push Notification via Firebase Cloud Messaging (FCM)
    const fcmServerKey = Deno.env.get('FCM_SERVER_KEY')
    if (fcmServerKey) {
      // In a real scenario, you'd fetch the recipient's FCM token from your 'users' table
      const fcmToken = record.fcmToken || '/topics/all' 
      
      const fcmPayload = {
        to: fcmToken,
        notification: {
          title: notificationTitle,
          body: notificationBody,
        },
        data: {
          type: type,
          payload: JSON.stringify(record)
        }
      }

      try {
        const fcmResponse = await fetch('https://fcm.googleapis.com/fcm/send', {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            'Authorization': `key=${fcmServerKey}`
          },
          body: JSON.stringify(fcmPayload)
        })
        console.log(`[Edge Function] FCM Response Status: ${fcmResponse.status}`)
      } catch (fcmError) {
        console.error(`[Edge Function Error] Failed to send FCM:`, fcmError.message)
      }
    } else {
      console.log(`[Edge Function] FCM_SERVER_KEY not set. Skipping actual push notification delivery.`)
    }

    // Response object
    const result = {
      success: true,
      deliveredAt: new Date().toISOString(),
      notification: {
        title: notificationTitle,
        body: notificationBody,
        payload: record
      }
    }

    return new Response(JSON.stringify(result), {
      headers: { ...corsHeaders, 'Content-Type': 'application/json' },
      status: 200,
    })
  } catch (error) {
    console.error(`[Edge Function Error]:`, error.message)
    return new Response(JSON.stringify({ success: false, error: error.message }), {
      headers: { ...corsHeaders, 'Content-Type': 'application/json' },
      status: 400,
    })
  }
})
