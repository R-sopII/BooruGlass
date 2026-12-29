/**
 * Swiss-Editorial Glass & Kinetic UI — Zero-Dependency Motion Kit
 * Import individual helpers as needed in any Web project.
 */

const prefersReducedMotion = () =>
  window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;

/**
 * 1. Circular Clip-Path Theme Reveal (View Transitions API)
 * @param {'dark'|'light'} nextMode
 * @param {MouseEvent|null} clickEvent - origin of expanding circle
 * @param {(mode: 'dark'|'light') => void} [onApply]
 */
export function toggleThemeWithReveal(nextMode, clickEvent = null, onApply = null) {
  const root = document.documentElement;
  const apply = () => {
    root.setAttribute('data-theme', nextMode);
    if (typeof onApply === 'function') onApply(nextMode);
  };

  if (typeof document.startViewTransition !== 'function' || prefersReducedMotion()) {
    apply();
    return;
  }

  const x = clickEvent?.clientX ?? window.innerWidth / 2;
  const y = clickEvent?.clientY ?? window.innerHeight / 2;
  const maxRadius = Math.hypot(
    Math.max(x, window.innerWidth - x),
    Math.max(y, window.innerHeight - y)
  );

  const transition = document.startViewTransition(() => {
    root.classList.add('theme-no-transition');
    apply();
    void root.offsetWidth;
    root.classList.remove('theme-no-transition');
  });

  transition.ready.then(() => {
    root.animate(
      {
        clipPath: [
          `circle(0px at ${x}px ${y}px)`,
          `circle(${maxRadius}px at ${x}px ${y}px)`,
        ],
      },
      {
        duration: 720,
        easing: 'cubic-bezier(0.22, 1, 0.36, 1)',
        fill: 'forwards',
        pseudoElement: '::view-transition-new(root)',
      }
    );
  }).catch(() => {});
}

/**
 * 2. Button Click Ripple (pairs with .ui-btn and .ui-btn-ripple in tokens.css)
 */
export function spawnButtonRipple(btn, e) {
  if (!btn || prefersReducedMotion()) return;
  const rect = btn.getBoundingClientRect();
  const size = Math.max(rect.width, rect.height);
  const ripple = document.createElement('span');
  ripple.className = 'ui-btn-ripple';
  ripple.style.width = `${size}px`;
  ripple.style.height = `${size}px`;
  ripple.style.left = `${(e.clientX - rect.left) - size / 2}px`;
  ripple.style.top = `${(e.clientY - rect.top) - size / 2}px`;
  btn.appendChild(ripple);
  setTimeout(() => ripple.remove(), 540);
}

/**
 * 3. 3D Magnetic Card Tilt + Specular Glare (pairs with .ui-card & .ui-card-glare)
 */
export function initMagneticCards(container, cardSelector = '.ui-card') {
  if (!container || prefersReducedMotion()) return () => {};
  let activeCard = null;

  const resetCard = (card) => {
    if (!card) return;
    card.classList.remove('is-tilting', 'is-pressing');
    card.style.removeProperty('--rx');
    card.style.removeProperty('--ry');
    card.style.removeProperty('--tx');
    card.style.removeProperty('--ty');
  };

  const onMove = (e) => {
    if (e.pointerType === 'touch') return;
    const card = e.target.closest(cardSelector);
    if (card !== activeCard) {
      resetCard(activeCard);
      activeCard = card;
    }
    if (!activeCard) return;
    const rect = activeCard.getBoundingClientRect();
    if (!rect.width || !rect.height) return;

    const px = Math.max(0, Math.min(1, (e.clientX - rect.left) / rect.width));
    const py = Math.max(0, Math.min(1, (e.clientY - rect.top) / rect.height));
    const nx = (px - 0.5) * 2;
    const ny = (py - 0.5) * 2;

    activeCard.classList.add('is-tilting');
    activeCard.style.setProperty('--rx', `${(-ny * 7.5).toFixed(2)}deg`);
    activeCard.style.setProperty('--ry', `${(nx * 8.5).toFixed(2)}deg`);
    activeCard.style.setProperty('--mx', `${(px * 100).toFixed(1)}%`);
    activeCard.style.setProperty('--my', `${(py * 100).toFixed(1)}%`);
    activeCard.style.setProperty('--tx', `${(-nx * 4.5).toFixed(1)}px`);
    activeCard.style.setProperty('--ty', `${(-ny * 4.5).toFixed(1)}px`);
  };

  const onDown = (e) => {
    const card = e.target.closest(cardSelector);
    if (card) card.classList.add('is-pressing');
  };
  const onUp = () => {
    if (activeCard) activeCard.classList.remove('is-pressing');
  };
  const onLeave = () => {
    resetCard(activeCard);
    activeCard = null;
  };

  container.addEventListener('pointermove', onMove, { passive: true });
  container.addEventListener('pointerdown', onDown, { passive: true });
  container.addEventListener('pointerleave', onLeave);
  window.addEventListener('pointerup', onUp, { passive: true });

  return () => {
    container.removeEventListener('pointermove', onMove);
    container.removeEventListener('pointerdown', onDown);
    container.removeEventListener('pointerleave', onLeave);
    window.removeEventListener('pointerup', onUp);
  };
}

/**
 * 4. Interactive Water Ripple Canvas (for Hero / Empty State background)
 */
export function initWaterRippleCanvas(canvas, host, options = {}) {
  if (!canvas || !host || prefersReducedMotion()) return () => {};
  const ctx = canvas.getContext('2d');
  if (!ctx) return () => {};

  const ripples = [];
  let width = 0;
  let height = 0;
  let lastX = -999;
  let lastY = -999;
  let lastMoveAt = performance.now();
  let rafId = 0;
  let destroyed = false;

  const resize = () => {
    const rect = host.getBoundingClientRect();
    width = Math.max(1, Math.floor(rect.width));
    height = Math.max(1, Math.floor(rect.height));
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    canvas.width = Math.floor(width * dpr);
    canvas.height = Math.floor(height * dpr);
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  };

  const addRipple = (x, y, opts = {}) => {
    ripples.push({
      x, y,
      born: performance.now(),
      duration: opts.duration || 1150,
      startR: opts.startR || 8,
      maxR: opts.maxR || 118,
      lineWidth: opts.lineWidth || 1.6,
      alpha: opts.alpha || 0.36,
      secondary: opts.secondary !== false,
    });
    if (ripples.length > 42) ripples.splice(0, ripples.length - 42);
    if (!rafId && !destroyed) rafId = requestAnimationFrame(draw);
  };

  const draw = (now) => {
    if (destroyed) return;
    if (now - lastMoveAt > 3200 && ripples.length < 3 && width > 100 && height > 100) {
      lastMoveAt = now - 900;
      addRipple(width * (0.2 + Math.random() * 0.6), height * (0.22 + Math.random() * 0.56), {
        maxR: 135, duration: 1850, alpha: 0.22, lineWidth: 1.2,
      });
    }

    ctx.clearRect(0, 0, width, height);
    const isLight = document.documentElement.getAttribute('data-theme') === 'light';
    const cssAccentRgb = getComputedStyle(document.documentElement).getPropertyValue('--accent-rgb').trim();
    const primaryRGB = options.primaryRGB || (isLight ? (cssAccentRgb || '231, 152, 33') : (cssAccentRgb && cssAccentRgb !== '231, 152, 33' ? cssAccentRgb : '243, 177, 74'));
    const subtleRGB = isLight ? '17, 17, 17' : '255, 255, 255';

    for (let i = ripples.length - 1; i >= 0; i--) {
      const rp = ripples[i];
      const t = (now - rp.born) / rp.duration;
      if (t >= 1) { ripples.splice(i, 1); continue; }
      const ease = 1 - Math.pow(1 - t, 3);
      const r = rp.startR + (rp.maxR - rp.startR) * ease;
      const fade = Math.pow(1 - t, 1.55);

      const grad = ctx.createRadialGradient(rp.x, rp.y, Math.max(0, r - 18), rp.x, rp.y, r + 4);
      grad.addColorStop(0, `rgba(${primaryRGB}, 0)`);
      grad.addColorStop(0.75, `rgba(${primaryRGB}, ${(rp.alpha * 0.24 * fade).toFixed(4)})`);
      grad.addColorStop(1, `rgba(${primaryRGB}, 0)`);
      ctx.fillStyle = grad;
      ctx.beginPath();
      ctx.arc(rp.x, rp.y, r + 4, 0, Math.PI * 2);
      ctx.fill();

      ctx.strokeStyle = `rgba(${primaryRGB}, ${(rp.alpha * fade).toFixed(4)})`;
      ctx.lineWidth = Math.max(0.5, rp.lineWidth * (1 - t * 0.55));
      ctx.beginPath();
      ctx.arc(rp.x, rp.y, r, 0, Math.PI * 2);
      ctx.stroke();

      if (rp.secondary && r > 20) {
        ctx.strokeStyle = `rgba(${subtleRGB}, ${(rp.alpha * 0.34 * fade).toFixed(4)})`;
        ctx.lineWidth = Math.max(0.4, rp.lineWidth * 0.65 * (1 - t * 0.5));
        ctx.beginPath();
        ctx.arc(rp.x, rp.y, r * 0.68, 0, Math.PI * 2);
        ctx.stroke();
      }
    }
    rafId = requestAnimationFrame(draw);
  };

  const onMove = (e) => {
    const rect = host.getBoundingClientRect();
    const x = e.clientX - rect.left;
    const y = e.clientY - rect.top;
    lastMoveAt = performance.now();
    const dist = Math.hypot(x - lastX, y - lastY);
    if (dist >= 22) {
      lastX = x; lastY = y;
      addRipple(x, y, { maxR: 88 + Math.min(50, dist * 0.65), duration: 1050, alpha: 0.32, lineWidth: 1.45 });
    }
  };

  const onDown = (e) => {
    const rect = host.getBoundingClientRect();
    const x = e.clientX - rect.left;
    const y = e.clientY - rect.top;
    lastMoveAt = performance.now();
    addRipple(x, y, { maxR: 180, duration: 1350, alpha: 0.48, lineWidth: 2.0 });
  };

  const ro = new ResizeObserver(resize);
  ro.observe(host);
  host.addEventListener('pointermove', onMove, { passive: true });
  host.addEventListener('pointerdown', onDown, { passive: true });
  resize();
  rafId = requestAnimationFrame(draw);

  return () => {
    destroyed = true;
    cancelAnimationFrame(rafId);
    ro.disconnect();
    host.removeEventListener('pointermove', onMove);
    host.removeEventListener('pointerdown', onDown);
  };
}

/**
 * 5. Dual-Layer Desktop Custom Cursor (0-latency dot + damped trailing ring)
 */
export function initCustomCursor() {
  if (!window.matchMedia || !window.matchMedia('(pointer: fine)').matches) return () => {};
  const ring = document.createElement('div');
  const dot = document.createElement('div');
  ring.className = 'ui-cursor-ring';
  dot.className = 'ui-cursor-dot';
  document.body.append(ring, dot);

  const reduced = prefersReducedMotion();
  let tx = -100, ty = -100, cx = -100, cy = -100, visible = false, rafId = 0;

  const show = (x, y) => {
    tx = x; ty = y;
    dot.style.transform = `translate3d(${x}px, ${y}px, 0)`;
    if (!visible) {
      cx = x; cy = y;
      ring.style.transform = `translate3d(${x}px, ${y}px, 0)`;
      visible = true;
      ring.classList.add('visible');
      dot.classList.add('visible');
      document.documentElement.classList.add('custom-cursor-active');
    }
  };
  const hide = () => {
    visible = false;
    ring.classList.remove('visible', 'pressing', 'interactive', 'text-ibeam');
    dot.classList.remove('visible', 'pressing', 'interactive', 'text-ibeam');
    document.documentElement.classList.remove('custom-cursor-active');
  };

  const tick = () => {
    if (visible) {
      cx = reduced ? tx : cx + (tx - cx) * 0.25;
      cy = reduced ? ty : cy + (ty - cy) * 0.25;
      ring.style.transform = `translate3d(${cx}px, ${cy}px, 0)`;
    }
    rafId = requestAnimationFrame(tick);
  };
  rafId = requestAnimationFrame(tick);

  const onMove = (e) => {
    if (e.pointerType && e.pointerType !== 'mouse' && e.pointerType !== 'pen') return hide();
    show(e.clientX, e.clientY);
    const t = e.target;
    const isText = !!t?.closest?.('input[type="text"], input[type="password"], input[type="search"], input[type="number"], textarea, [contenteditable="true"]');
    const isInteractive = !isText && !!t?.closest?.('button, a, select, label, [role="button"], .ui-card');
    ring.classList.toggle('text-ibeam', isText);
    dot.classList.toggle('text-ibeam', isText);
    ring.classList.toggle('interactive', isInteractive);
    dot.classList.toggle('interactive', isInteractive);
  };
  const onDown = (e) => {
    if (e.pointerType && e.pointerType !== 'mouse' && e.pointerType !== 'pen') return;
    show(e.clientX, e.clientY);
    ring.classList.add('pressing');
    dot.classList.add('pressing');
  };
  const onUp = () => { ring.classList.remove('pressing'); dot.classList.remove('pressing'); };

  document.addEventListener('pointermove', onMove, { passive: true });
  document.addEventListener('pointerdown', onDown, { passive: true });
  document.addEventListener('pointerup', onUp, { passive: true });
  document.addEventListener('pointerleave', hide);
  window.addEventListener('blur', hide);

  return () => {
    cancelAnimationFrame(rafId);
    hide();
    ring.remove();
    dot.remove();
    document.removeEventListener('pointermove', onMove);
    document.removeEventListener('pointerdown', onDown);
    document.removeEventListener('pointerup', onUp);
    document.removeEventListener('pointerleave', hide);
    window.removeEventListener('blur', hide);
  };
}
