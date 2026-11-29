import { createClient } from "npm:@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};

const reply = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { ...cors, "Content-Type": "application/json" },
  });

Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return reply({ error: "Method not allowed" }, 405);

  const url = Deno.env.get("SUPABASE_URL");
  const anonKey = Deno.env.get("SUPABASE_ANON_KEY");
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!url || !anonKey || !serviceKey) return reply({ error: "Server auth is not configured" }, 500);

  const bearer = req.headers.get("Authorization") ?? "";
  const token = bearer.startsWith("Bearer ") ? bearer.slice(7) : "";
  if (!token) return reply({ error: "Sign in required" }, 401);

  const userClient = createClient(url, anonKey, {
    global: { headers: { Authorization: `Bearer ${token}` } },
    auth: { persistSession: false, autoRefreshToken: false },
  });
  const { data: authData, error: authError } = await userClient.auth.getUser(token);
  if (authError || !authData.user) return reply({ error: "Invalid session" }, 401);

  const admin = createClient(url, serviceKey, {
    auth: { persistSession: false, autoRefreshToken: false },
  });

  try {
    const body = await req.json();
    if (body.action === "create_shopkeeper") {
      const { data: adminRow, error: adminError } = await admin
        .from("platform_admins")
        .select("user_id")
        .eq("user_id", authData.user.id)
        .maybeSingle();
      if (adminError || !adminRow) return reply({ error: "Platform administrator access required" }, 403);

      const email = String(body.email ?? "").trim().toLowerCase();
      const displayName = String(body.display_name ?? "").trim();
      if (!email.includes("@") || displayName.length < 2) {
        return reply({ error: "Valid email and shopkeeper name are required" }, 400);
      }

      const alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789!@#$";
      const random = new Uint8Array(18);
      crypto.getRandomValues(random);
      const temporaryPassword = Array.from(random, (n) => alphabet[n % alphabet.length]).join("") + "aA7!";
      const { data, error } = await admin.auth.admin.createUser({
        email,
        password: temporaryPassword,
        email_confirm: true,
        user_metadata: { display_name: displayName },
        app_metadata: { account_type: "shopkeeper", must_change_password: true },
      });
      if (error || !data.user) return reply({ error: error?.message ?? "Could not create account" }, 400);
      const { error: ledgerError } = await admin.from("platform_issued_accounts").insert({
        user_id: data.user.id,
        email,
        display_name: displayName,
        created_by: authData.user.id,
        account_status: "active",
      });
      if (ledgerError) {
        await admin.auth.admin.deleteUser(data.user.id);
        return reply({ error: "Account ledger could not be created; user creation was rolled back" }, 500);
      }

      return reply({
        user_id: data.user.id,
        email: data.user.email,
        temporary_password: temporaryPassword,
        must_change_password: true,
        message: "Account created. Give this temporary password to the shopkeeper once; it is not stored or shown again.",
      }, 201);
    }

    if (body.action === "set_shopkeeper_status") {
      const { data: adminRow, error: adminError } = await admin
        .from("platform_admins")
        .select("user_id")
        .eq("user_id", authData.user.id)
        .maybeSingle();
      if (adminError || !adminRow) return reply({ error: "Platform administrator access required" }, 403);
      const userId = String(body.user_id ?? "");
      const nextStatus = String(body.status ?? "");
      if (!userId || !["active", "suspended", "closed"].includes(nextStatus)) {
        return reply({ error: "Valid user ID and account status are required" }, 400);
      }
      const { data: targetUser, error: targetError } = await admin.auth.admin.getUserById(userId);
      if (targetError || !targetUser.user) return reply({ error: "Shopkeeper account not found" }, 404);
      const { error: authUpdateError } = await admin.auth.admin.updateUserById(userId, {
        app_metadata: { ...targetUser.user.app_metadata, account_status: nextStatus },
        ban_duration: nextStatus === "active" ? "none" : "876000h",
      });
      if (authUpdateError) return reply({ error: authUpdateError.message }, 400);
      const { error: ledgerUpdateError } = await admin.from("platform_issued_accounts")
        .update({ account_status: nextStatus, updated_at: new Date().toISOString() })
        .eq("user_id", userId);
      if (ledgerUpdateError) return reply({ error: "Auth access changed but account ledger update failed" }, 500);
      return reply({ ok: true, user_id: userId, account_status: nextStatus });
    }

    if (body.action === "clear_first_login_flag") {
      const newPassword = String(body.new_password ?? "");
      if (newPassword.length < 10 || !authData.user.email) {
        return reply({ error: "The new password must be at least 10 characters" }, 400);
      }
      const { data: passwordCheck, error: passwordError } = await userClient.auth.signInWithPassword({
        email: authData.user.email,
        password: newPassword,
      });
      if (passwordError || passwordCheck.user?.id !== authData.user.id) {
        return reply({ error: "Could not verify the newly changed password" }, 400);
      }
      const { data: current, error: readError } = await admin.auth.admin.getUserById(authData.user.id);
      if (readError || !current.user) return reply({ error: "Could not verify account" }, 400);
      if (current.user.app_metadata?.must_change_password !== true) {
        return reply({ ok: true, message: "No password-change flag is pending" });
      }
      const { error } = await admin.auth.admin.updateUserById(authData.user.id, {
        app_metadata: { ...current.user.app_metadata, must_change_password: false },
      });
      if (error) return reply({ error: "Password updated, but account flag could not be cleared" }, 500);
      return reply({ ok: true });
    }

    return reply({ error: "Unknown action" }, 400);
  } catch (_error) {
    return reply({ error: "Invalid request" }, 400);
  }
});
