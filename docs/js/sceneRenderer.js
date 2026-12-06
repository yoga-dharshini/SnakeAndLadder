import * as THREE from 'three';
import { OrbitControls } from 'three/addons/controls/OrbitControls.js';
import { BOARD_SPAN, SnakeLadderManager } from './gameLogic.js';

const SNAKE_COLORS = [
  0x17eb9e, // Neon emerald
  0xff408c, // Coral magenta
  0xff9426, // Electric amber-orange
  0xb859ff, // Neon violet
  0x33d9ff, // Cyan-turquoise
];

const PARTICLE_COUNT = 44;

export class SceneRenderer {
  constructor(canvas, snakeLadderManager) {
    this.canvas = canvas;
    this.manager = snakeLadderManager;
    this.arMode = false;

    this.scene = new THREE.Scene();

    this.camera = new THREE.PerspectiveCamera(
      46,
      window.innerWidth / window.innerHeight,
      0.05,
      30
    );
    this.#setDefaultCameraPose();

    this.renderer = new THREE.WebGLRenderer({
      canvas: this.canvas,
      antialias: true,
      alpha: true,
      powerPreference: 'high-performance',
    });
    this.renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    this.renderer.setSize(window.innerWidth, window.innerHeight);
    this.renderer.outputColorSpace = THREE.SRGBColorSpace;

    this.controls = new OrbitControls(this.camera, this.canvas);
    this.controls.enableDamping = true;
    this.controls.dampingFactor = 0.08;
    this.controls.minDistance = 0.42;
    this.controls.maxDistance = 2.0;
    this.controls.maxPolarAngle = Math.PI * 0.47;
    this.controls.target.set(0, 0.02, 0.04);
    this.controls.update();

    this.boardRoot = new THREE.Group();
    this.scene.add(this.boardRoot);

    this.#setupLights();
    this.#setupArenaBackdrop();
    this.#buildBoard();
    this.#buildDice();
    this.#buildPlayers();
    this.#buildParticles();

    window.addEventListener('resize', () => this.onResize());
  }

  #setDefaultCameraPose() {
    this.camera.position.set(0, 0.72, 0.68);
  }

  resetView() {
    this.#setDefaultCameraPose();
    this.controls.target.set(0, 0.02, 0.04);
    this.boardRoot.position.set(0, 0, 0);
    this.boardRoot.scale.setScalar(1);
    this.controls.update();
  }

  setArMode(enabled) {
    this.arMode = enabled;
    this.arenaGroup.visible = !enabled;
  }

  onResize() {
    const w = window.innerWidth;
    const h = window.innerHeight;
    this.camera.aspect = w / h;
    this.camera.updateProjectionMatrix();
    this.renderer.setSize(w, h);
  }

  #setupLights() {
    const ambient = new THREE.AmbientLight(0xd8e8ff, 1.35);
    this.scene.add(ambient);

    const keyLight = new THREE.DirectionalLight(0xffffff, 1.85);
    keyLight.position.set(0.7, 1.8, 0.9);
    this.scene.add(keyLight);

    const rimLight = new THREE.DirectionalLight(0x00e5ff, 0.75);
    rimLight.position.set(-0.9, 0.6, -0.8);
    this.scene.add(rimLight);
  }

  #setupArenaBackdrop() {
    this.arenaGroup = new THREE.Group();

    const grid = new THREE.GridHelper(3.2, 32, 0x00e5ff, 0x1b2559);
    grid.position.y = -0.032;
    grid.material.opacity = 0.28;
    grid.material.transparent = true;
    this.arenaGroup.add(grid);

    // Subtle cosmic starfield
    const starCount = 260;
    const positions = new Float32Array(starCount * 3);
    for (let i = 0; i < starCount; i++) {
      const angle = Math.random() * Math.PI * 2;
      const radius = 1.6 + Math.random() * 4.5;
      positions[i * 3] = Math.cos(angle) * radius;
      positions[i * 3 + 1] = -0.2 + Math.random() * 3.0;
      positions[i * 3 + 2] = Math.sin(angle) * radius;
    }
    const starGeo = new THREE.BufferGeometry();
    starGeo.setAttribute('position', new THREE.BufferAttribute(positions, 3));
    const starMat = new THREE.PointsMaterial({
      color: 0x7ce8ff,
      size: 0.02,
      transparent: true,
      opacity: 0.65,
    });
    this.arenaGroup.add(new THREE.Points(starGeo, starMat));

    this.scene.add(this.arenaGroup);
  }

  #buildBoard() {
    const half = BOARD_SPAN * 0.5;

    // 1. Base 3D slab
    const slabGeo = new THREE.BoxGeometry(BOARD_SPAN + 0.025, 0.028, BOARD_SPAN + 0.025);
    const slabMat = new THREE.MeshStandardMaterial({
      color: 0x12173d,
      roughness: 0.45,
      metalness: 0.35,
    });
    const slab = new THREE.Mesh(slabGeo, slabMat);
    slab.position.y = -0.015;
    this.boardRoot.add(slab);

    // 2. Glowing neon cyan outer rim rails
    const rHalf = half + 0.016;
    const rThick = 0.006;
    const rimMat = new THREE.MeshStandardMaterial({
      color: 0x00e0ff,
      emissive: 0x00b4d8,
      emissiveIntensity: 0.9,
      roughness: 0.25,
    });
    const rimConfigs = [
      [BOARD_SPAN + 0.038, rThick, rThick, 0, 0.002, rHalf],
      [BOARD_SPAN + 0.038, rThick, rThick, 0, 0.002, -rHalf],
      [rThick, rThick, BOARD_SPAN + 0.038, -rHalf, 0.002, 0],
      [rThick, rThick, BOARD_SPAN + 0.038, rHalf, 0.002, 0],
    ];
    for (const [w, h, d, x, y, z] of rimConfigs) {
      const mesh = new THREE.Mesh(new THREE.BoxGeometry(w, h, d), rimMat);
      mesh.position.set(x, y, z);
      this.boardRoot.add(mesh);
    }

    // 3. Numbered 10x10 board surface
    const boardTex = this.#createBoardTexture();
    const topGeo = new THREE.PlaneGeometry(BOARD_SPAN, BOARD_SPAN);
    const topMat = new THREE.MeshStandardMaterial({
      map: boardTex,
      roughness: 0.55,
      metalness: 0.1,
      emissive: 0x10183a,
      emissiveIntensity: 0.25,
    });
    const topMesh = new THREE.Mesh(topGeo, topMat);
    topMesh.rotation.x = -Math.PI / 2;
    topMesh.position.y = 0.001;
    this.boardRoot.add(topMesh);

    // 4. 3D Gold Ladders
    const ladderMat = new THREE.MeshStandardMaterial({
      color: 0xffd147,
      emissive: 0x8a5e00,
      emissiveIntensity: 0.45,
      roughness: 0.28,
      metalness: 0.72,
    });
    for (const [start, end] of this.manager.ladders.entries()) {
      const [x0, z0] = SnakeLadderManager.getSquareCenterXZ(start, 0);
      const [x1, z1] = SnakeLadderManager.getSquareCenterXZ(end, 0);
      this.#addLadderMesh(x0, z0, x1, z1, ladderMat);
    }

    // 5. 3D Colorful Snakes
    let snakeIdx = 0;
    for (const [head, tail] of this.manager.snakes.entries()) {
      const [hx, hz] = SnakeLadderManager.getSquareCenterXZ(head, 0);
      const [tx, tz] = SnakeLadderManager.getSquareCenterXZ(tail, 0);
      const color = SNAKE_COLORS[snakeIdx % SNAKE_COLORS.length];
      this.#addSnakeMesh(hx, hz, tx, tz, color);
      snakeIdx++;
    }
  }

  #createBoardTexture() {
    const size = 1024;
    const canvas = document.createElement('canvas');
    canvas.width = size;
    canvas.height = size;
    const ctx = canvas.getContext('2d');

    ctx.fillStyle = '#0c102b';
    ctx.fillRect(0, 0, size, size);

    const cell = size / 10;
    ctx.textAlign = 'center';
    ctx.textBaseline = 'middle';

    for (let sq = 1; sq <= 100; sq++) {
      const row = SnakeLadderManager.getRow(sq);
      const col = SnakeLadderManager.getCol(sq);
      const left = col * cell;
      const top = (9 - row) * cell;

      const rx = left + 2.5;
      const ry = top + 2.5;
      const rw = cell - 5;
      const rh = cell - 5;
      const even = (row + col) % 2 === 0;

      let fill;
      let stroke;
      if (sq === 100) {
        fill = 'rgb(55, 36, 120)';
        stroke = 'rgb(255, 215, 64)';
      } else if (this.manager.hasLadder(sq)) {
        fill = 'rgb(22, 62, 88)';
        stroke = 'rgb(255, 209, 102)';
      } else if (this.manager.hasSnake(sq)) {
        fill = 'rgb(72, 22, 74)';
        stroke = 'rgb(255, 82, 130)';
      } else {
        fill = even ? 'rgb(20, 32, 78)' : 'rgb(42, 24, 92)';
        stroke = even ? 'rgb(0, 210, 255)' : 'rgb(157, 78, 221)';
      }

      this.#roundRect(ctx, rx, ry, rw, rh, 9);
      ctx.fillStyle = fill;
      ctx.fill();
      ctx.lineWidth = 2.8;
      ctx.strokeStyle = stroke;
      ctx.stroke();

      ctx.font = 'bold 31px Inter, system-ui, sans-serif';
      ctx.fillStyle = sq === 100 ? 'rgb(255, 224, 102)' : 'rgb(236, 248, 255)';
      ctx.fillText(String(sq), rx + rw * 0.5, ry + rh * 0.5);

      if (sq === 100) {
        ctx.font = 'bold 15px Inter, system-ui, sans-serif';
        ctx.fillStyle = 'rgb(255, 215, 64)';
        ctx.fillText('GOAL', rx + rw * 0.5, ry + 16);
      } else if (sq === 1) {
        ctx.font = 'bold 14px Inter, system-ui, sans-serif';
        ctx.fillStyle = 'rgb(0, 229, 255)';
        ctx.fillText('START', rx + rw * 0.5, ry + rh - 14);
      }
    }

    const texture = new THREE.CanvasTexture(canvas);
    texture.colorSpace = THREE.SRGBColorSpace;
    texture.anisotropy = 8;
    return texture;
  }

  #roundRect(ctx, x, y, w, h, r) {
    ctx.beginPath();
    ctx.moveTo(x + r, y);
    ctx.arcTo(x + w, y, x + w, y + h, r);
    ctx.arcTo(x + w, y + h, x, y + h, r);
    ctx.arcTo(x, y + h, x, y, r);
    ctx.arcTo(x, y, x + w, y, r);
    ctx.closePath();
  }

  #addCylinderBetween(p1, p2, radiusTop, radiusBottom, material, parent) {
    const dir = new THREE.Vector3().subVectors(p2, p1);
    const len = dir.length();
    if (len < 0.001) return;
    const geo = new THREE.CylinderGeometry(radiusTop, radiusBottom, len, 10);
    const mesh = new THREE.Mesh(geo, material);
    mesh.position.addVectors(p1, p2).multiplyScalar(0.5);
    mesh.quaternion.setFromUnitVectors(new THREE.Vector3(0, 1, 0), dir.normalize());
    parent.add(mesh);
  }

  #addLadderMesh(x0, z0, x1, z1, mat) {
    const dx = x1 - x0;
    const dz = z1 - z0;
    const len = Math.hypot(dx, dz);
    if (len < 0.01) return;

    const px = (-dz / len) * 0.013;
    const pz = (dx / len) * 0.013;
    const yBase = 0.014;

    const a0 = new THREE.Vector3(x0 + px, yBase, z0 + pz);
    const a1 = new THREE.Vector3(x1 + px, yBase, z1 + pz);
    const b0 = new THREE.Vector3(x0 - px, yBase, z0 - pz);
    const b1 = new THREE.Vector3(x1 - px, yBase, z1 - pz);

    this.#addCylinderBetween(a0, a1, 0.0038, 0.0038, mat, this.boardRoot);
    this.#addCylinderBetween(b0, b1, 0.0038, 0.0038, mat, this.boardRoot);

    const rungs = Math.max(3, Math.floor(len / 0.036));
    for (let i = 1; i < rungs; i++) {
      const t = i / rungs;
      const rx = x0 + dx * t;
      const rz = z0 + dz * t;
      this.#addCylinderBetween(
        new THREE.Vector3(rx + px, yBase, rz + pz),
        new THREE.Vector3(rx - px, yBase, rz - pz),
        0.0028,
        0.0028,
        mat,
        this.boardRoot
      );
    }
  }

  #addSnakeMesh(hx, hz, tx, tz, colorHex) {
    const dx = tx - hx;
    const dz = tz - hz;
    const len = Math.hypot(dx, dz);
    if (len < 0.01) return;

    const px = -dz / len;
    const pz = dx / len;

    const snakeMat = new THREE.MeshStandardMaterial({
      color: colorHex,
      emissive: colorHex,
      emissiveIntensity: 0.25,
      roughness: 0.35,
      metalness: 0.15,
    });

    // Sculpted 3D snake head + eyes
    const headMesh = new THREE.Mesh(new THREE.SphereGeometry(0.0145, 14, 12), snakeMat);
    headMesh.position.set(hx, 0.02, hz);
    this.boardRoot.add(headMesh);

    const eyeMat = new THREE.MeshBasicMaterial({ color: 0xffffff });
    const eyeOffsets = [
      [px * 0.007, 0.028, pz * 0.007],
      [-px * 0.007, 0.028, -pz * 0.007],
    ];
    for (const [ox, oy, oz] of eyeOffsets) {
      const eye = new THREE.Mesh(new THREE.SphereGeometry(0.003, 8, 8), eyeMat);
      eye.position.set(hx + ox, oy, hz + oz);
      this.boardRoot.add(eye);
    }

    const segments = 16;
    let prev = new THREE.Vector3(hx, 0.018, hz);
    let prevR = 0.0105;

    for (let i = 1; i <= segments; i++) {
      const t = i / segments;
      const wave = Math.sin(t * Math.PI * 3.0) * 0.022 * (1 - 0.35 * t);
      const cx = hx + dx * t + px * wave;
      const cz = hz + dz * t + pz * wave;
      const cy = 0.015 + Math.sin(t * Math.PI) * 0.008;
      const r = 0.0105 * (1 - 0.72 * t);

      const curr = new THREE.Vector3(cx, cy, cz);
      this.#addCylinderBetween(prev, curr, r, prevR, snakeMat, this.boardRoot);
      prev = curr;
      prevR = r;
    }
  }

  #buildDice() {
    const diceSize = 0.088;
    const faceOrder = [3, 4, 1, 6, 2, 5]; // +X, -X, +Y, -Y, +Z, -Z
    const materials = faceOrder.map((faceVal) => {
      const tex = this.#createDiceFaceTexture(faceVal);
      return new THREE.MeshStandardMaterial({
        map: tex,
        roughness: 0.3,
        metalness: 0.15,
      });
    });

    this.diceMesh = new THREE.Mesh(
      new THREE.BoxGeometry(diceSize, diceSize, diceSize),
      materials
    );
    this.diceSize = diceSize;
    this.diceOffsetX = 0.22;
    this.diceOffsetZ = BOARD_SPAN * 0.5 + 0.09;
    this.diceMesh.rotation.order = 'YXZ';
    this.boardRoot.add(this.diceMesh);
  }

  #createDiceFaceTexture(faceValue) {
    const size = 160;
    const canvas = document.createElement('canvas');
    canvas.width = size;
    canvas.height = size;
    const ctx = canvas.getContext('2d');

    ctx.fillStyle = '#0c102b';
    ctx.fillRect(0, 0, size, size);

    this.#roundRect(ctx, 5, 5, size - 10, size - 10, 20);
    ctx.fillStyle = 'rgb(20, 24, 62)';
    ctx.fill();
    ctx.lineWidth = 6;
    ctx.strokeStyle = 'rgb(0, 229, 255)';
    ctx.stroke();

    const c = size * 0.5;
    const lo = size * 0.26;
    const hi = size * 0.74;
    const r = size * 0.085;

    const drawPip = (x, y) => {
      ctx.beginPath();
      ctx.arc(x, y, r * 1.48, 0, Math.PI * 2);
      ctx.fillStyle = 'rgba(0, 229, 255, 0.42)';
      ctx.fill();

      ctx.beginPath();
      ctx.arc(x, y, r, 0, Math.PI * 2);
      ctx.fillStyle = 'rgb(240, 252, 255)';
      ctx.fill();
    };

    if (faceValue === 1 || faceValue === 3 || faceValue === 5) drawPip(c, c);
    if (faceValue >= 2) {
      drawPip(lo, lo);
      drawPip(hi, hi);
    }
    if (faceValue >= 4) {
      drawPip(hi, lo);
      drawPip(lo, hi);
    }
    if (faceValue === 6) {
      drawPip(lo, c);
      drawPip(hi, c);
    }

    const tex = new THREE.CanvasTexture(canvas);
    tex.colorSpace = THREE.SRGBColorSpace;
    return tex;
  }

  #buildPlayers() {
    this.playerTokens = [];
    const configs = [
      { bodyColor: 0x1f94ff, ringColor: 0x00e5ff }, // Player 1 Blue
      { bodyColor: 0xff385c, ringColor: 0xff8ca6 }, // Player 2 Red
    ];

    for (const cfg of configs) {
      const group = new THREE.Group();

      const bodyMat = new THREE.MeshStandardMaterial({
        color: cfg.bodyColor,
        emissive: cfg.bodyColor,
        emissiveIntensity: 0.2,
        roughness: 0.28,
        metalness: 0.25,
      });

      const base = new THREE.Mesh(
        new THREE.CylinderGeometry(0.015, 0.018, 0.01, 20),
        bodyMat
      );
      base.position.y = 0.007;
      group.add(base);

      const neck = new THREE.Mesh(
        new THREE.CylinderGeometry(0.006, 0.013, 0.032, 20),
        bodyMat
      );
      neck.position.y = 0.028;
      group.add(neck);

      const crown = new THREE.Mesh(new THREE.SphereGeometry(0.012, 16, 14), bodyMat);
      crown.position.y = 0.052;
      group.add(crown);

      const ringMat = new THREE.MeshStandardMaterial({
        color: cfg.ringColor,
        emissive: cfg.ringColor,
        emissiveIntensity: 0.75,
        roughness: 0.2,
      });
      const ring = new THREE.Mesh(
        new THREE.CylinderGeometry(0.021, 0.021, 0.004, 24),
        ringMat
      );
      ring.position.y = 0.003;
      group.add(ring);

      this.boardRoot.add(group);
      this.playerTokens.push({ group, bodyMat, ringMat });
    }
  }

  #buildParticles() {
    const half = BOARD_SPAN * 0.55;
    this.particlePositions = new Float32Array(PARTICLE_COUNT * 3);
    this.particleSpeeds = new Float32Array(PARTICLE_COUNT);

    for (let i = 0; i < PARTICLE_COUNT; i++) {
      const fx = (((i * 37) % 100) / 100) * 2 - 1;
      const fz = (((i * 73) % 100) / 100) * 2 - 1;
      this.particlePositions[i * 3] = fx * half;
      this.particlePositions[i * 3 + 1] = (i % 10) * 0.022;
      this.particlePositions[i * 3 + 2] = fz * half;
      this.particleSpeeds[i] = 0.03 + (i % 5) * 0.012;
    }

    const geo = new THREE.BufferGeometry();
    geo.setAttribute(
      'position',
      new THREE.BufferAttribute(this.particlePositions, 3)
    );
    const mat = new THREE.PointsMaterial({
      color: 0x59e6ff,
      size: 0.014,
      transparent: true,
      opacity: 0.7,
      blending: THREE.AdditiveBlending,
      depthWrite: false,
    });
    this.particles = new THREE.Points(geo, mat);
    this.boardRoot.add(this.particles);
  }

  render(deltaSec, elapsedSec, gameManager) {
    // Update floating particles
    for (let i = 0; i < PARTICLE_COUNT; i++) {
      let y = this.particlePositions[i * 3 + 1] + this.particleSpeeds[i] * deltaSec;
      if (y > 0.24) y = 0.005;
      this.particlePositions[i * 3 + 1] = y;
    }
    this.particles.geometry.attributes.position.needsUpdate = true;

    // Update dice transform
    const dice = gameManager.diceController;
    this.diceMesh.position.set(
      this.diceOffsetX,
      this.diceSize * 0.5 + 0.01 + dice.renderBounceY,
      this.diceOffsetZ
    );
    const deg2rad = Math.PI / 180;
    this.diceMesh.rotation.set(
      dice.renderRotX * deg2rad,
      dice.renderRotY * deg2rad,
      dice.renderRotZ * deg2rad
    );

    // Update player token transforms & active pulse
    const players = gameManager.playerController;
    for (let p = 0; p < 2; p++) {
      const token = this.playerTokens[p];
      token.group.position.set(
        players.renderX[p],
        players.renderY[p],
        players.renderZ[p]
      );
      const isActive = p === gameManager.currentPlayer;
      const pulse = isActive
        ? 0.28 + 0.22 * Math.sin(elapsedSec * 5.0)
        : 0.1;
      token.bodyMat.emissiveIntensity = pulse;
      token.ringMat.emissiveIntensity = isActive ? 0.95 : 0.35;
    }

    this.controls.update();
    this.renderer.render(this.scene, this.camera);
  }
}
