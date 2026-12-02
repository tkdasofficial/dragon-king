package com.dragonking.supabase.config

/**
 * Direct Supabase backend link configuration for the Dragon King Android app.
 * Contains only public client connection values (Project URL + public anon key).
 * Never place privileged secrets (service_role, SB_PAT, DB passwords) here.
 */
object SupabaseBackendConfig {
    const val SUPABASE_URL: String = "https://lchinvushgmccsvuvggo.supabase.co"
    const val SUPABASE_ANON_KEY: String = "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJpc3MiOiJzdXBhYmFzZSIsInJlZiI6ImxjaGludnVzaGdtY2NzdnV2Z2dvIiwicm9sZSI6ImFub24iLCJpYXQiOjE3OTYxOTM2MDIsImV4cCI6MjExMTc2OTYwMn0.cJi5aJae1SCPznBVMGmFAgh6CO0HlLo_7Mr87bg5lvg"
    const val GOOGLE_ANDROID_CLIENT_ID: String = "722400605431-dl497841g5s8mvg4qtualdad48dqc5ki.apps.googleusercontent.com"
    const val GOOGLE_WEB_CLIENT_ID: String = "722400605431-qrjd1pbj3a44dfrjj19m5dnup0b15dme.apps.googleusercontent.com"
}
