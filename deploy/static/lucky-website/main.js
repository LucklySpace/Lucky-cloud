/* Lucky Cloud 官网交互：WebGL 流光背景 · 滚动进场 · 头部态 · 移动菜单 · 产品窗视差 */
(function () {
  'use strict';

  var reduceMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;

  /* ============================================================
     Hero 流光背景 —— WebGL 片元着色器（域扭曲 fbm 噪声 = 有机流动的丝绸光）
     纯原生 WebGL，无任何外部依赖；不支持时静默回退到 CSS 渐变。
     ============================================================ */
  (function heroFx() {
    var canvas = document.getElementById('heroFx');
    if (!canvas || reduceMotion) return;
    var gl = canvas.getContext('webgl', { antialias: false, alpha: true, premultipliedAlpha: false })
          || canvas.getContext('experimental-webgl');
    if (!gl) return;

    var VS = 'attribute vec2 p;void main(){gl_Position=vec4(p,0.0,1.0);}';
    var FS = [
      'precision highp float;',
      'uniform vec2 u_res;',
      'uniform float u_time;',
      'float hash(vec2 p){p=fract(p*vec2(123.34,456.21));p+=dot(p,p+45.32);return fract(p.x*p.y);}',
      'float noise(vec2 p){vec2 i=floor(p),f=fract(p);float a=hash(i),b=hash(i+vec2(1.,0.)),c=hash(i+vec2(0.,1.)),d=hash(i+vec2(1.,1.));vec2 u=f*f*(3.-2.*f);return mix(mix(a,b,u.x),mix(c,d,u.x),u.y);}',
      'float fbm(vec2 p){float v=0.,a=0.5;for(int i=0;i<6;i++){v+=a*noise(p);p=p*2.03+vec2(11.3,7.7);a*=0.5;}return v;}',
      'void main(){',
      '  vec2 uv=gl_FragCoord.xy/u_res.xy;',
      '  float asp=u_res.x/u_res.y;',
      '  vec2 p=vec2(uv.x*asp,uv.y)*2.0;',
      '  float t=u_time*0.04;',
      '  vec2 q=vec2(fbm(p+vec2(0.0,t)),fbm(p+vec2(5.2,-t*0.8)));',
      '  vec2 r=vec2(fbm(p+2.4*q+vec2(1.7,9.2)+0.11*t),fbm(p+2.4*q+vec2(8.3,2.8)-0.09*t));',
      '  float f=fbm(p+2.8*r);',
      // 稀疏的亮丝：高对比 + 高次幂，让绝大多数区域保持纯黑，仅最亮的流动细丝透出
      '  float wisp=pow(smoothstep(0.52,0.96,f),2.6);',
      '  float fil=pow(smoothstep(0.80,1.0,f),1.8);',
      '  vec3 blue=vec3(0.22,0.42,1.0);',
      '  vec3 cyan=vec3(0.40,0.82,1.0);',
      '  vec3 vio=vec3(0.52,0.40,1.0);',
      '  vec3 col=vec3(0.006,0.008,0.014);',              // 近纯黑底
      '  col+=blue*wisp*0.9;',
      '  col+=cyan*fil*1.15;',
      '  col+=vio*pow(wisp,1.5)*0.30;',
      // 中心压暗，把光推向四周，正文落在纯黑上
      '  float cd=smoothstep(0.12,0.72,length((uv-vec2(0.5,0.42))*vec2(asp,1.0)));',
      '  col*=mix(0.34,1.0,cd);',
      '  col*=mix(1.0,0.28,smoothstep(0.55,1.0,uv.y));',  // 底部淡出，融入页面
      '  col=col/(col+0.7);',                             // 色调映射，避免过曝
      '  gl_FragColor=vec4(col,1.0);',
      '}'
    ].join('\n');

    function compile(type, src) {
      var s = gl.createShader(type);
      gl.shaderSource(s, src);
      gl.compileShader(s);
      return s;
    }
    var prog = gl.createProgram();
    gl.attachShader(prog, compile(gl.VERTEX_SHADER, VS));
    gl.attachShader(prog, compile(gl.FRAGMENT_SHADER, FS));
    gl.linkProgram(prog);
    if (!gl.getProgramParameter(prog, gl.LINK_STATUS)) return;
    gl.useProgram(prog);

    var buf = gl.createBuffer();
    gl.bindBuffer(gl.ARRAY_BUFFER, buf);
    gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 3, -1, -1, 3]), gl.STATIC_DRAW);
    var loc = gl.getAttribLocation(prog, 'p');
    gl.enableVertexAttribArray(loc);
    gl.vertexAttribPointer(loc, 2, gl.FLOAT, false, 0, 0);

    var uRes = gl.getUniformLocation(prog, 'u_res');
    var uTime = gl.getUniformLocation(prog, 'u_time');
    var DPR = Math.min(window.devicePixelRatio || 1, 1.5);
    var running = true, raf = 0, start = 0;

    function resize() {
      var r = canvas.getBoundingClientRect();
      canvas.width = Math.max(1, Math.floor(r.width * DPR));
      canvas.height = Math.max(1, Math.floor(r.height * DPR));
      gl.viewport(0, 0, canvas.width, canvas.height);
    }
    function frame(t) {
      if (!running) return;
      if (!start) start = t;
      gl.uniform2f(uRes, canvas.width, canvas.height);
      gl.uniform1f(uTime, (t - start) * 0.001);
      gl.drawArrays(gl.TRIANGLES, 0, 3);
      raf = requestAnimationFrame(frame);
    }
    var rt;
    window.addEventListener('resize', function () { clearTimeout(rt); rt = setTimeout(resize, 180); });
    document.addEventListener('visibilitychange', function () {
      running = !document.hidden;
      if (running) { cancelAnimationFrame(raf); start = 0; raf = requestAnimationFrame(frame); }
    });
    resize();
    raf = requestAnimationFrame(frame);
  })();

  /* 滚动进场：滚动 + rAF 手动判定，首屏内容立即显示，下方滚动到再进场 */
  var revealEls = Array.prototype.slice.call(document.querySelectorAll('.reveal'));
  if (revealEls.length) {
    if (reduceMotion) {
      revealEls.forEach(function (el) { el.classList.add('in'); });
    } else {
      var ticking = false;
      var check = function () {
        ticking = false;
        var vh = window.innerHeight || 800;
        for (var i = revealEls.length - 1; i >= 0; i--) {
          var el = revealEls[i];
          var rc = el.getBoundingClientRect();
          if (rc.top < vh * 0.92 && rc.bottom > 0) {
            el.classList.add('in');
            revealEls.splice(i, 1);
          }
        }
        if (!revealEls.length) {
          window.removeEventListener('scroll', onScrollReveal);
          window.removeEventListener('resize', onScrollReveal);
        }
      };
      var onScrollReveal = function () {
        if (!ticking) { ticking = true; requestAnimationFrame(check); }
      };
      check();
      window.addEventListener('scroll', onScrollReveal, { passive: true });
      window.addEventListener('resize', onScrollReveal);
    }
  }

  /* 头部滚动态 */
  var header = document.getElementById('siteHeader');
  if (header) {
    var onScroll = function () { header.classList.toggle('scrolled', window.scrollY > 8); };
    onScroll();
    window.addEventListener('scroll', onScroll, { passive: true });
  }

  /* 移动端菜单 */
  var toggle = document.getElementById('navToggle');
  var nav = document.getElementById('navLinks');
  if (toggle && header) {
    toggle.addEventListener('click', function () {
      var open = header.classList.toggle('nav-open');
      toggle.setAttribute('aria-expanded', open ? 'true' : 'false');
    });
    if (nav) {
      nav.addEventListener('click', function (e) {
        if (e.target.tagName === 'A') {
          header.classList.remove('nav-open');
          toggle.setAttribute('aria-expanded', 'false');
        }
      });
    }
  }

  /* 产品窗指针视差（克制，仅精确指针设备） */
  var stage = document.querySelector('.hero-stage');
  var win = stage ? stage.querySelector('.app-window') : null;
  if (stage && win && !reduceMotion && window.matchMedia('(pointer: fine)').matches) {
    stage.addEventListener('mousemove', function (e) {
      var r = stage.getBoundingClientRect();
      var px = (e.clientX - r.left) / r.width - 0.5;
      var py = (e.clientY - r.top) / r.height - 0.5;
      win.style.transform = 'perspective(2400px) rotateY(' + (px * 4) + 'deg) rotateX(' + (3 - py * 3) + 'deg)';
    });
    stage.addEventListener('mouseleave', function () { win.style.transform = ''; });
  }
})();
