package com.espresso.lab

internal object AppConfig {
    const val SUPABASE_URL = "https://aizvoccuyuzmnpedolbu.supabase.co"

    // This is the public/publishable key used by the web app. It is not a
    // service-role secret; database RLS policies remain the security boundary.
    const val SUPABASE_ANON_KEY = "sb_publishable_qvdROpWTP1yFBnKliRVrgw_ICjQJomE"
}
