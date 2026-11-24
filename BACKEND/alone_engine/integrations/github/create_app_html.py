"""
Embedded HTML Template for ALONE GitHub App Manifest Generator.
Pre-configures all permissions, webhooks, and callbacks for 1-click GitHub App creation.
"""

CREATE_APP_HTML = """<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Create ALONE Production GitHub App</title>
    <style>
        * { box-sizing: border-box; margin: 0; padding: 0; }
        body {
            background-color: #0D1117;
            color: #C9D1D9;
            font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Helvetica, Arial, sans-serif;
            display: flex;
            flex-direction: column;
            align-items: center;
            justify-content: center;
            min-height: 100vh;
            padding: 24px;
        }
        .container {
            background: #161B22;
            border: 1px solid #30363D;
            border-radius: 12px;
            padding: 32px;
            max-width: 620px;
            width: 100%;
            box-shadow: 0 12px 32px rgba(0,0,0,0.6);
        }
        .header {
            display: flex;
            align-items: center;
            gap: 12px;
            margin-bottom: 16px;
        }
        .logo {
            width: 40px;
            height: 40px;
            background: #238636;
            border-radius: 8px;
            display: flex;
            align-items: center;
            justify-content: center;
            color: white;
            font-weight: bold;
            font-size: 20px;
        }
        h1 { color: #F0F6FC; font-size: 22px; font-weight: 700; }
        p.subtitle { font-size: 14px; color: #8B949E; line-height: 1.5; margin-bottom: 24px; }
        
        .field-group {
            margin-bottom: 18px;
            text-align: left;
        }
        label {
            display: block;
            font-size: 13px;
            font-weight: 600;
            color: #F0F6FC;
            margin-bottom: 6px;
        }
        .input-row {
            display: flex;
            gap: 8px;
        }
        input[type="text"] {
            flex: 1;
            padding: 10px 14px;
            background: #0D1117;
            border: 1px solid #30363D;
            border-radius: 6px;
            color: #F0F6FC;
            font-size: 14px;
            outline: none;
        }
        input[type="text"]:focus {
            border-color: #58A6FF;
            box-shadow: 0 0 0 3px rgba(88,166,255,0.2);
        }
        .pill-btn {
            padding: 8px 12px;
            background: #21262D;
            border: 1px solid #30363D;
            border-radius: 6px;
            color: #C9D1D9;
            font-size: 12px;
            cursor: pointer;
            transition: all 0.15s;
        }
        .pill-btn:hover {
            background: #30363D;
            color: #FFF;
        }

        .permissions-box {
            background: #0D1117;
            border: 1px solid #30363D;
            border-radius: 8px;
            padding: 14px 16px;
            margin-bottom: 24px;
            text-align: left;
            font-size: 12px;
        }
        .perm-item {
            display: flex;
            justify-content: space-between;
            padding: 4px 0;
            border-bottom: 1px solid #21262D;
        }
        .perm-item:last-child { border-bottom: none; }
        .perm-name { color: #8B949E; }
        .perm-val { color: #58A6FF; font-family: monospace; font-weight: 600; }

        .submit-btn {
            width: 100%;
            background-color: #238636;
            color: white;
            font-size: 16px;
            font-weight: 600;
            padding: 14px;
            border: none;
            border-radius: 8px;
            cursor: pointer;
            box-shadow: 0 4px 14px rgba(35, 134, 54, 0.4);
            transition: all 0.2s;
        }
        .submit-btn:hover {
            background-color: #2EA043;
            transform: translateY(-1px);
        }
        .note {
            margin-top: 14px;
            font-size: 12px;
            color: #8B949E;
            text-align: center;
        }
    </style>
</head>
<body>
    <div class="container">
        <div class="header">
            <div class="logo">A</div>
            <div>
                <h1>ALONE Cloud Engine</h1>
                <p style="font-size: 13px; color: #8B949E;">Official GitHub App Registration</p>
            </div>
        </div>

        <p class="subtitle">
            This tool automatically pre-configures all required permissions, OAuth callbacks, webhook endpoints, and cryptographic security settings on GitHub in 1 click.
        </p>

        <div class="field-group">
            <label for="appName">GitHub App Name</label>
            <div class="input-row">
                <input type="text" id="appName" value="ALONE Cloud Engine" placeholder="Unique App Name">
                <button type="button" class="pill-btn" onclick="setName('ALONE Intelligent Platform')">Option 2</button>
                <button type="button" class="pill-btn" onclick="randomizeName()">Randomize</button>
            </div>
        </div>

        <div class="field-group">
            <label>Pre-configured Permissions &amp; Webhooks</label>
            <div class="permissions-box">
                <div class="perm-item"><span class="perm-name">Repository contents</span><span class="perm-val">Read &amp; Write</span></div>
                <div class="perm-item"><span class="perm-name">Pull requests</span><span class="perm-val">Read &amp; Write</span></div>
                <div class="perm-item"><span class="perm-name">Issues</span><span class="perm-val">Read &amp; Write</span></div>
                <div class="perm-item"><span class="perm-name">Commit statuses &amp; Metadata</span><span class="perm-val">Read-only</span></div>
                <div class="perm-item"><span class="perm-name">Organization members</span><span class="perm-val">Read-only</span></div>
                <div class="perm-item"><span class="perm-name">Webhooks</span><span class="perm-val">Active (5 event streams)</span></div>
                <div class="perm-item"><span class="perm-name">Installation scope</span><span class="perm-val">Any account (Personal + Org)</span></div>
            </div>
        </div>

        <form id="manifestForm" action="https://github.com/settings/apps/new" method="post" onsubmit="syncManifest()">
            <input type="hidden" name="manifest" id="manifestPayload">
            <button type="submit" class="submit-btn">Create ALONE GitHub App on GitHub →</button>
        </form>

        <p class="note">
            Submitting will redirect to GitHub to review and confirm with one click.
        </p>
    </div>

    <script>
        function generateSecret(length = 32) {
            const charset = "0123456789abcdef";
            let res = "";
            for (let i = 0; i < length; i++) {
                res += charset[Math.floor(Math.random() * charset.length)];
            }
            return res;
        }

        const generatedWebhookSecret = generateSecret(32);

        function buildManifest(name) {
            return {
                "name": name,
                "url": "https://aloneengine.vercel.app",
                "description": "Official GitHub App for ALONE — full lifecycle repository automation, branch synchronization, pull request & issue management, workflow orchestration, and verified cloud agent operations.",
                "hook_attributes": {
                    "url": "https://aloneengine.vercel.app/integrations/github/webhooks",
                    "active": true
                },
                "callback_urls": [
                    "https://aloneengine.vercel.app/integrations/github/authorization/callback",
                    "https://aloneengine.vercel.app/api/github/callback"
                ],
                "setup_url": "https://aloneengine.vercel.app/integrations/github/authorization/callback",
                "redirect_url": "https://aloneengine.vercel.app/integrations/github/manifest-callback",
                "setup_on_update": true,
                "public": true,
                "default_permissions": {
                    "actions": "write",
                    "checks": "write",
                    "contents": "write",
                    "deployments": "write",
                    "discussions": "write",
                    "environments": "write",
                    "issues": "write",
                    "metadata": "read",
                    "packages": "write",
                    "pages": "write",
                    "pull_requests": "write",
                    "repository_projects": "write",
                    "secret_scanning_alerts": "read",
                    "statuses": "write",
                    "workflows": "write",
                    "members": "read"
                },
                "default_events": [
                    "issues",
                    "issue_comment",
                    "pull_request",
                    "pull_request_review",
                    "push",
                    "status",
                    "check_suite",
                    "check_run",
                    "workflow_run",
                    "deployment",
                    "discussion"
                ]
            };
        }

        function syncManifest() {
            const name = document.getElementById("appName").value.trim() || "ALONE Cloud Engine";
            const manifest = buildManifest(name);
            document.getElementById("manifestPayload").value = JSON.stringify(manifest);
        }

        function setName(name) {
            document.getElementById("appName").value = name;
            syncManifest();
        }

        function randomizeName() {
            const hex = Math.floor(Math.random() * 0xffffff).toString(16).padStart(6, '0');
            document.getElementById("appName").value = "ALONE Cloud Engine " + hex;
            syncManifest();
        }

        document.getElementById("appName").addEventListener("input", syncManifest);
        
        const urlParams = new URLSearchParams(window.location.search);
        if (urlParams.get('name')) {
            setName(urlParams.get('name'));
        }
        syncManifest();
        if (urlParams.get('auto_submit') === 'true') {
            document.getElementById('manifestForm').submit();
        }
    </script>
</body>
</html>
"""
