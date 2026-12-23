// Only the strip below the horizon needs to be rendered each frame.
(function startOcean() {
  const canvas = document.querySelector('#ocean');
  const gl = canvas.getContext('webgl2', { antialias: false, depth: false, alpha: true });
  if (!gl) return;

  const vertex = `#version 300 es
    out vec2 uv;
    void main() {
      uv = vec2(gl_VertexID == 1 ? 2. : 0., gl_VertexID == 2 ? 2. : 0.);
      gl_Position = vec4(uv * 2. - 1., 0., 1.);
    }`;

  // One small, tileable surface per wavelength range. Store horizontal
  // slopes and elevation so distant waves can be filtered before shading.
  const tileSizes = `vec3(30., 6.9, 1.55)`;
  const waves = `#version 300 es
    precision highp float;
    in vec2 uv;
    uniform float time;
    uniform vec4 modes[48];
    layout(location=0) out vec4 swell;
    layout(location=1) out vec4 chop;
    layout(location=2) out vec4 ripple;

    void main() {
      vec3 x = vec3(0.), z = vec3(0.), y = vec3(0.);
      for (int i = 0; i < 48; ++i) {
        vec4 m = modes[i];
        vec2 dir = normalize(m.xy);
        // Deep water dispersion: angular speed = sqrt(g * wave number).
        vec3 k = 6.283185 * length(m.xy) / ${tileSizes};
        vec3 phase = 6.283185 * dot(uv, m.xy) + m.z * vec3(1., 3., 7.)
                   + time * sqrt(9.81 * k);
        vec3 slope = m.w * cos(phase);
        x += slope * dir.x;
        z += slope * dir.y;
        y += m.w * sin(phase) / k;
      }
      vec3 h = y * (48. / ${tileSizes});
      swell  = vec4(.5 + .14 * vec3(x.x, z.x, h.x), 1.);
      chop   = vec4(.5 + .14 * vec3(x.y, z.y, h.y), 1.);
      ripple = vec4(.5 + .14 * vec3(x.z, z.z, h.z), 1.);
    }`;

  const water = `#version 300 es
    precision highp float;
    in vec2 uv;
    uniform sampler2D swell, chop, ripple;
    uniform float aspect;
    uniform float time;
    out vec4 color;

    const vec3 sizes = ${tileSizes};
    vec2 dx, dz;
    vec3 sampleSea(sampler2D field, vec2 p, float size) {
      return (textureGrad(field, p / size, dx / size, dz / size).xyz - .5) / .14;
    }

    void main() {
      float d = 1. - uv.y;
      float x = (uv.x - .5) * aspect;
      vec2 ray = vec2(x * 1.06, 1.);
      float angle = .265 * d + .008;
      vec2 p = ray * (1.72 / angle);
      dx = dFdx(p);
      dz = dFdy(p) * .61;

      // Project onto the swell first, then resolve the shorter waves riding it.
      vec3 a = sampleSea(swell, p, sizes.x);
      p -= ray * (.018 * a.z / angle);
      a = sampleSea(swell, p, sizes.x);
      vec3 b = sampleSea(chop, p - a.xy * .018, sizes.y);
      p -= ray * (.0026 * b.z / angle);
      vec3 c = sampleSea(ripple, p - b.xy * .003, sizes.z);
      // Wind crosses the water in patches. Small ripples respond more than
      // the underlying swell, leaving quieter stretches between wave groups.
      float breeze = .5 + .28 * sin(dot(p, vec2(.62, .25)) - .94 * time)
                        + .22 * sin(dot(p, vec2(-.31, .46)) + 1.21 * time);
      vec2 slope = .027 * a.xy + mix(.015, .022, breeze) * b.xy
                              + mix(.005, .014, breeze) * c.xy;
      vec3 normal = normalize(vec3(-slope.x, 1., -slope.y));
      vec3 reflected = reflect(normalize(vec3(x, -angle, 1.)), normal);

      // Reflections of the wide bank of light in the mist above the water.
      // Integrate the soft horizon across the pixel footprint. The reflected
      // sky broadens with distance, avoiding pinprick flashes at grazing angles.
      float slopeBlur = .001 + .085 * pow(fwidth(reflected.y), 2.);
      float variance = .014 + slopeBlur;
      float sky = sqrt(.014 / variance) * exp(-reflected.y * reflected.y / variance);
      float light = exp(-6. * reflected.x * reflected.x);
      float glint = exp(-180. * reflected.y * reflected.y);
      float value = .069 + (.25 + .275 * light) * sky + .135 * glint * light;
      float mist = exp(-5.6 * d);
      value = mix(value, .57 + .39 * exp(-3. * x * x), mist);
      value *= 1. - .76 * smoothstep(.51, .90, d);
      color = vec4(vec3(.967, .989, 1.012) * value + .022, 1.);
    }`;

  function shader(type, source) {
    const s = gl.createShader(type);
    gl.shaderSource(s, source);
    gl.compileShader(s);
    return s;
  }

  function program(fragment) {
    const p = gl.createProgram();
    for (const s of [shader(gl.VERTEX_SHADER, vertex), shader(gl.FRAGMENT_SHADER, fragment)]) {
      gl.attachShader(p, s);
      gl.deleteShader(s);
    }
    gl.linkProgram(p);
    if (!gl.getProgramParameter(p, gl.LINK_STATUS)) throw Error(gl.getProgramInfoLog(p));
    return p;
  }

  const grid = 256;
  const fields = gl.createFramebuffer();
  gl.bindFramebuffer(gl.FRAMEBUFFER, fields);
  const surface = program(water);
  gl.useProgram(surface);
  const aspect = gl.getUniformLocation(surface, 'aspect');
  const windClock = gl.getUniformLocation(surface, 'time');
  const attachments = ['swell', 'chop', 'ripple'].map((name, i) => {
    gl.activeTexture(gl.TEXTURE0 + i);
    const texture = gl.createTexture();
    gl.bindTexture(gl.TEXTURE_2D, texture);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR_MIPMAP_LINEAR);
    gl.texStorage2D(gl.TEXTURE_2D, 9, gl.RGBA8, grid, grid);
    gl.uniform1i(gl.getUniformLocation(surface, name), i);
    const slot = gl.COLOR_ATTACHMENT0 + i;
    gl.framebufferTexture2D(gl.FRAMEBUFFER, slot, gl.TEXTURE_2D, texture, 0);
    return slot;
  });
  gl.drawBuffers(attachments);
  if (gl.checkFramebufferStatus(gl.FRAMEBUFFER) !== gl.FRAMEBUFFER_COMPLETE) return;

  // Integer frequencies meet at the tile edges. Spread directions around
  // the incoming swell and vary the starting phases deterministically.
  const spectrum = program(waves);
  gl.useProgram(spectrum);
  const clock = gl.getUniformLocation(spectrum, 'time');
  const modes = [];
  for (let i = 0; i < 48; i++) {
    const angle = .24 + Math.sin(i * 2.4 + .23) * (.70 + i / 57);
    const freq = 4.5 + i * .45;
    modes.push(Math.round(freq * Math.sin(angle)), Math.round(freq * Math.cos(angle)),
               6.283 * ((i * i * .618 + .26) % 1), .26 - i * .00265);
  }
  gl.uniform4fv(gl.getUniformLocation(spectrum, 'modes[0]'), modes);

  let request, last = 0, time = 0;
  const reduced = matchMedia('(prefers-reduced-motion: reduce)');

  function frame(now) {
    // Keep the swell slow and avoid jumping forward after a suspended tab.
    if (last) time += Math.min(50, now - last) * .00021;
    last = now;
    gl.bindFramebuffer(gl.FRAMEBUFFER, fields);
    gl.viewport(0, 0, grid, grid);
    gl.useProgram(spectrum);
    gl.uniform1f(clock, time);
    gl.drawArrays(gl.TRIANGLES, 0, 3);

    gl.bindFramebuffer(gl.FRAMEBUFFER, null);
    gl.viewport(0, 0, canvas.width, canvas.height);
    gl.useProgram(surface);
    gl.uniform1f(windClock, time);
    for (let i = 0; i < 3; i++) {
      gl.activeTexture(gl.TEXTURE0 + i);
      gl.generateMipmap(gl.TEXTURE_2D);
    }
    gl.drawArrays(gl.TRIANGLES, 0, 3);
    if (!reduced.matches) request = requestAnimationFrame(frame);
  }

  function refresh() {
    cancelAnimationFrame(request);
    if (document.hidden || gl.isContextLost()) return;
    const { width, height } = canvas.getBoundingClientRect();
    // Render at device resolution up to the area of a 4K water strip.
    const scale = Math.min(devicePixelRatio, Math.sqrt(2600000 / (width * height)));
    const w = Math.round(width * scale), h = Math.round(height * scale);
    if (canvas.width !== w) canvas.width = w;
    if (canvas.height !== h) canvas.height = h;
    last = 0;
    gl.useProgram(surface);
    gl.uniform1f(aspect, Math.min(2.4, .27 * width / height));
    request = requestAnimationFrame(frame);
  }

  const observer = new ResizeObserver(refresh);
  observer.observe(canvas);
  document.addEventListener('visibilitychange', refresh);
  reduced.addEventListener('change', refresh);
  canvas.addEventListener('webglcontextlost', event => {
    event.preventDefault();
    cancelAnimationFrame(request);
    observer.disconnect();
    document.removeEventListener('visibilitychange', refresh);
    reduced.removeEventListener('change', refresh);
    canvas.addEventListener('webglcontextrestored', startOcean, { once: true });
  }, { once: true });
})();
