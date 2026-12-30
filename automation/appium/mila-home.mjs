import assert from "node:assert/strict";

const server = (process.env.APPIUM_SERVER_URL || "http://127.0.0.1:4723").replace(/\/$/, "");
const apk = process.env.MILA_APK;
if (!apk) throw new Error("Set MILA_APK to the built debug APK before running the Appium suite.");

async function command(method, path, body) {
  const response = await fetch(server + path, {
    method,
    headers: { "content-type": "application/json" },
    body: body === undefined ? undefined : JSON.stringify(body)
  });
  const payload = await response.json().catch(() => ({}));
  if (!response.ok || payload.value?.error) throw new Error("Appium command failed: " + JSON.stringify(payload));
  return payload;
}

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

async function main() {
  let sessionId;
  try {
    const created = await command("POST", "/session", {
      capabilities: { alwaysMatch: {
        platformName: "Android",
        "appium:automationName": "UiAutomator2",
        "appium:app": apk,
        "appium:appPackage": "com.milagro.browser",
        "appium:appActivity": "com.milagro.browser.browser.BrowserActivity",
        "appium:noReset": false,
        "appium:newCommandTimeout": 90
      }}
    });
    sessionId = created.value?.sessionId || created.sessionId;
    assert.ok(sessionId, "Appium did not return a session ID.");

    const find = async (using, value) => {
      const result = await command("POST", "/session/" + sessionId + "/element", {using, value});
      const data = result.value || {};
      return data["element-6066-11e4-a52e-4f735466cecf"] || data.ELEMENT;
    };
    const findAll = async (using, value) => {
      const result = await command("POST", "/session/" + sessionId + "/elements", {using, value});
      return Array.isArray(result.value) ? result.value : [];
    };
    const waitFor = async (using, value, timeoutMs = 10000) => {
      const deadline = Date.now() + timeoutMs;
      let lastError;
      while (Date.now() < deadline) {
        try { return await find(using, value); }
        catch (error) { lastError = error; await sleep(250); }
      }
      throw lastError || new Error("Timed out finding " + value);
    };

    await waitFor("accessibility id", "Mila Browse");
    await waitFor("accessibility id", "More tools");
    const tabs = await waitFor("accessibility id", "Tabs, 1 open");
    assert.ok((await findAll("xpath", "//android.widget.EditText")).length > 0, "Native search editor is missing.");
    assert.equal((await findAll("xpath", "//*[@text='Quick links' or @text='Recently visited' or @text='Bookmarks']")).length,
      0, "New Tab must not contain a bookmarks/history dashboard.");
    await command("POST", "/session/" + sessionId + "/element/" + tabs + "/click", {});
    await waitFor("xpath", "//*[@text='Profiles']");
    console.log("Appium: native Home and Profiles overlay checks passed.");
  } finally {
    if (sessionId) await command("DELETE", "/session/" + sessionId).catch(() => {});
  }
}
main().catch((error) => { console.error(error); process.exitCode = 1; });
