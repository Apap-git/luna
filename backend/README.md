# LUNA Hi-Fi cloud setup (Supabase)

LUNA keeps its music files and playback local. The current cloud feature syncs only the profile name, quality preference, Audio Lab switch and enabled catalogue switches.

## One-time setup

1. Create a Supabase project at https://supabase.com/.
2. In **Project Settings → API**, copy the **Project URL** and the client-side **publishable key** (or legacy `anon` key). Do not copy `service_role` / secret keys into the Android app.
3. Open **SQL Editor** in the Supabase dashboard and run `supabase_schema.sql` from this folder.
4. In **Authentication → Providers**, make sure Email sign-in is enabled. Supabase may require email confirmation before the first sign-in; the app will show that message after registration.
5. In LUNA, open **Settings → Account**, paste the Project URL and publishable/anon key, create an account, then sign in.
6. Tap **Synchronize settings**. On another device, sign into the same account and tap it there too.

## What sync does

The first sync creates the user's settings row. Later syncs compare the local change timestamp with `updated_at` in Supabase. The newer copy wins (simple last-write-wins). A future version should replace this with per-field conflict resolution and sync for playlists/favourites.

The table has Row Level Security enabled. Policies bind every operation to `auth.uid() = user_id`; the SQL revokes client-role grants before granting only select/insert/update to authenticated users. Never disable RLS for this table.

No music files, local file paths, listening history, passwords or Jamendo client ID are sent to Supabase. The access and refresh tokens are encrypted locally with an AES-GCM key stored in Android Keystore. The project URL and public/publishable key are stored as normal app preferences; they are public client configuration, not server secrets.
