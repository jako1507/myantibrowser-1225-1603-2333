"use strict";

(() => {
  const page = window.wrappedJSObject;
  const seed = PROFILE_SEED;

  function random(initial) {
    let state = initial >>> 0;
    return () => {
      state = (state + 0x6D2B79F5) >>> 0;
      let t = state;
      t = Math.imul(t ^ (t >>> 15), t | 1);
      t ^= t + Math.imul(t ^ (t >>> 7), t | 61);
      return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
    };
  }

  // Canvas: asl rasm o'zgarmaydi, nusxasiga seed bo'yicha mikro-shovqin qo'shiladi.
  const nativeToDataURL = window.HTMLCanvasElement.prototype.toDataURL;

  exportFunction(function (type, quality) {
    try {
      const width = this.width;
      const height = this.height;
      if (width > 0 && height > 0) {
        const copy = document.createElement("canvas");
        copy.width = width;
        copy.height = height;
        const context = copy.getContext("2d");
        context.drawImage(this, 0, 0);
        const next = random(seed ^ Math.imul(width, 31) ^ height);
        for (let i = 0; i < 16; i++) {
          const x = Math.floor(next() * width);
          const y = Math.floor(next() * height);
          const pixel = context.getImageData(x, y, 1, 1);
          const channel = pixel.data[3] === 255 ? Math.floor(next() * 3) : 3;
          pixel.data[channel] = pixel.data[channel] ^ 1;
          context.putImageData(pixel, x, y);
        }
        return nativeToDataURL.call(copy, type, quality);
      }
    } catch (error) {
      // Tainted canvas: asl funksiya o'zining odatiy xatosini beradi.
    }
    return nativeToDataURL.call(this, type, quality);
  }, page.HTMLCanvasElement.prototype, { defineAs: "toDataURL" });

  // WebGL: GPU nomi profil seed'i bo'yicha barqaror tanlanadi.
  const gpus = [
    ["Qualcomm", "Adreno (TM) 750"],
    ["Qualcomm", "Adreno (TM) 740"],
    ["Qualcomm", "Adreno (TM) 650"],
    ["ARM", "Mali-G715"],
    ["ARM", "Mali-G710"],
    ["ARM", "Mali-G610"]
  ];
  const gpu = gpus[seed % gpus.length];

  function patchWebGL(name) {
    if (!page[name]) return;
    const prototype = page[name].prototype;
    const original = prototype.getParameter;
    exportFunction(function (parameter) {
      const context = this.wrappedJSObject || this;
      const value = original.call(context, parameter);
      if (value === null) return value;
      if (parameter === 37445) return gpu[0];
      if (parameter === 37446 || parameter === 7937) return gpu[1];
      return value;
    }, prototype, { defineAs: "getParameter" });
  }

  patchWebGL("WebGLRenderingContext");
  patchWebGL("WebGL2RenderingContext");
})();
