"use strict";

const NATIVE_APP = "browser";
const FILTER = { urls: ["<all_urls>"] };
const attempts = new Set();
const wait = () => new Promise(resolve => setTimeout(resolve, 300));

function askConfig() {
  return browser.runtime.sendNativeMessage(NATIVE_APP, { type: "getConfig" })
    .then(config => {
      if (!config || !config.proxyType) throw new Error("empty config");
      return config;
    })
    .catch(() => wait().then(askConfig));
}

const configPromise = askConfig();

function toProxyInfo(c) {
  if (c.proxyType === "direct") return { type: "direct" };
  if (c.proxyType === "socks5") {
    const info = { type: "socks", host: c.host, port: c.port, proxyDNS: true };
    if (c.username) {
      info.username = c.username;
      info.password = c.password;
    }
    return info;
  }
  return { type: "http", host: c.host, port: c.port };
}

browser.proxy.onRequest.addListener(() => configPromise.then(toProxyInfo), FILTER);

browser.webRequest.onAuthRequired.addListener(
  details => {
    if (!details.isProxy) return {};
    return configPromise.then(c => {
      if (!c.username) return {};
      if (attempts.has(details.requestId)) return { cancel: true };
      attempts.add(details.requestId);
      return { authCredentials: { username: c.username, password: c.password } };
    });
  },
  FILTER,
  ["blocking"]
);

const forget = details => attempts.delete(details.requestId);
browser.webRequest.onCompleted.addListener(forget, FILTER);
browser.webRequest.onErrorOccurred.addListener(forget, FILTER);

function seedFrom(text) {
  let hash = 2166136261;
  for (let i = 0; i < text.length; i++) {
    hash = Math.imul(hash ^ text.charCodeAt(i), 16777619);
  }
  return hash >>> 0;
}

function sendReady() {
  browser.runtime.sendNativeMessage(NATIVE_APP, { type: "ready" })
    .catch(() => wait().then(sendReady));
}

configPromise
  .then(c => browser.contentScripts.register({
    matches: ["<all_urls>"],
    js: [
      { code: "var PROFILE_SEED = " + seedFrom(c.profileId) + ";" },
      { file: "content.js" }
    ],
    runAt: "document_start",
    allFrames: true,
    matchAboutBlank: true
  }))
  .catch(error => console.error(error))
  .then(sendReady);
