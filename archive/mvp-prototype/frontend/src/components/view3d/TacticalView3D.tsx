import React, { useEffect, useRef, useState } from 'react';
import * as THREE from 'three';
import { api } from '../../api/client';
import { useTalosStore, type Camera3DMode } from '../../store/useTalosStore';
import type { TerrainMap, UnitTemplate } from '../../types/talos';
import { getElevationAt } from '../../utils/tactical';

interface Props {
  compactUavOnly?: boolean;
  overrideMap?: TerrainMap | null;
}

const SURFACE_COLORS_3D: Record<number, number> = {
  0: 0x4b5e3d, // OPEN
  1: 0x8b8378, // ROAD
  2: 0x264b2c, // FOREST
  3: 0x1e5c8a, // WATER
  4: 0x5c606c, // URBAN
  5: 0x33544e, // SWAMP
  6: 0xc2893e, // KSS
  7: 0x8c2e2e, // MINEFIELD
  8: 0x6f5337, // TRENCH
  9: 0xbac4ce, // BRIDGE
};

function createUnitMesh(archetype: string, faction: string, thermal: boolean, thermalSig: number): THREE.Group {
  const group = new THREE.Group();
  let mainColor =
    faction === 'BLUE' ? 0x3b82f6 : faction === 'RED' ? 0xef4444 : faction === 'CIVILIAN' ? 0x22c55e : 0xeab308;
  let accentColor =
    faction === 'BLUE' ? 0x93c5fd : faction === 'RED' ? 0xfca5a5 : faction === 'CIVILIAN' ? 0x86efac : 0xfef08a;

  if (thermal) {
    const heat = Math.min(1, Math.max(0.35, thermalSig));
    const v = Math.round(145 + heat * 110);
    mainColor = (v << 16) | (v << 8) | v;
    accentColor = 0xffffff;
  }

  const mat = thermal
    ? new THREE.MeshBasicMaterial({ color: mainColor })
    : new THREE.MeshStandardMaterial({ color: mainColor, roughness: 0.55, metalness: 0.25 });
  const darkMat = thermal
    ? new THREE.MeshBasicMaterial({ color: accentColor })
    : new THREE.MeshStandardMaterial({ color: 0x1e293b, roughness: 0.8 });
  const accentMat = thermal
    ? new THREE.MeshBasicMaterial({ color: 0xffffff })
    : new THREE.MeshStandardMaterial({ color: accentColor, roughness: 0.4, emissive: accentColor, emissiveIntensity: 0.15 });

  switch (archetype) {
    case 'TANK': {
      const hull = new THREE.Mesh(new THREE.BoxGeometry(15, 4.5, 9), mat);
      hull.position.y = 2.6;
      group.add(hull);
      const turret = new THREE.Mesh(new THREE.BoxGeometry(7.5, 3, 6.5), accentMat);
      turret.position.set(0.5, 6.2, 0);
      group.add(turret);
      const barrel = new THREE.Mesh(new THREE.CylinderGeometry(0.45, 0.55, 13, 8), darkMat);
      barrel.rotation.z = Math.PI / 2;
      barrel.position.set(9.5, 6.3, 0);
      group.add(barrel);
      break;
    }
    case 'IFV': {
      const hull = new THREE.Mesh(new THREE.BoxGeometry(13.5, 4.2, 7.5), mat);
      hull.position.y = 2.3;
      group.add(hull);
      const turret = new THREE.Mesh(new THREE.BoxGeometry(5, 2.5, 5), accentMat);
      turret.position.set(1.5, 5.4, 0);
      group.add(turret);
      const barrel = new THREE.Mesh(new THREE.CylinderGeometry(0.28, 0.35, 8.5, 6), darkMat);
      barrel.rotation.z = Math.PI / 2;
      barrel.position.set(6.8, 5.6, 0);
      group.add(barrel);
      break;
    }
    case 'ARTILLERY': {
      const hull = new THREE.Mesh(new THREE.BoxGeometry(15, 5, 7.5), mat);
      hull.position.y = 2.8;
      group.add(hull);
      const barrel = new THREE.Mesh(new THREE.CylinderGeometry(0.45, 0.55, 16, 8), darkMat);
      barrel.rotation.z = Math.PI / 3;
      barrel.position.set(5, 9.5, 0);
      group.add(barrel);
      break;
    }
    case 'MRAP':
    case 'VEHICLE_LIGHT':
    case 'CIVILIAN_CAR': {
      const body = new THREE.Mesh(new THREE.BoxGeometry(10.5, 3.8, 5.5), mat);
      body.position.y = 2.3;
      group.add(body);
      const cab = new THREE.Mesh(new THREE.BoxGeometry(5.2, 2.5, 5.0), accentMat);
      cab.position.set(-0.5, 5.2, 0);
      group.add(cab);
      break;
    }
    case 'UAV': {
      const core = new THREE.Mesh(new THREE.BoxGeometry(3.2, 1.2, 3.2), accentMat);
      group.add(core);
      const arm1 = new THREE.Mesh(new THREE.BoxGeometry(8, 0.4, 0.6), darkMat);
      arm1.rotation.y = Math.PI / 4;
      group.add(arm1);
      const arm2 = new THREE.Mesh(new THREE.BoxGeometry(8, 0.4, 0.6), darkMat);
      arm2.rotation.y = -Math.PI / 4;
      group.add(arm2);
      break;
    }
    case 'UAV_FIXED': {
      const fuse = new THREE.Mesh(new THREE.ConeGeometry(1.1, 8, 6), accentMat);
      fuse.rotation.z = -Math.PI / 2;
      group.add(fuse);
      const wing = new THREE.Mesh(new THREE.BoxGeometry(2.0, 0.35, 13), mat);
      group.add(wing);
      break;
    }
    case 'COMMAND_POST':
    case 'CHECKPOINT': {
      const base = new THREE.Mesh(new THREE.BoxGeometry(14, 5.5, 11), mat);
      base.position.y = 2.8;
      group.add(base);
      const mast = new THREE.Mesh(new THREE.CylinderGeometry(0.25, 0.35, 18, 6), accentMat);
      mast.position.set(4, 11, 3);
      group.add(mast);
      break;
    }
    default: {
      // Infantry / Border Patrol 3-soldier tactical cluster
      const offsets = [
        [0, 0],
        [-3.2, 2.6],
        [-3.2, -2.6],
      ];
      for (const [ox, oz] of offsets) {
        const body = new THREE.Mesh(new THREE.CylinderGeometry(0.95, 1.15, 3.2, 6), mat);
        body.position.set(ox, 1.8, oz);
        group.add(body);
        const head = new THREE.Mesh(new THREE.SphereGeometry(0.85, 6, 6), accentMat);
        head.position.set(ox, 4.0, oz);
        group.add(head);
      }
      break;
    }
  }

  // Subtle selection beacon ring (non-thermal)
  if (!thermal) {
    const ring = new THREE.Mesh(
      new THREE.RingGeometry(8.5, 10.5, 24),
      new THREE.MeshBasicMaterial({ color: accentColor, side: THREE.DoubleSide, transparent: true, opacity: 0.75 })
    );
    ring.rotation.x = -Math.PI / 2;
    ring.position.y = 0.6;
    ring.name = 'selRing';
    ring.visible = false;
    group.add(ring);
  }

  return group;
}

export const TacticalView3D: React.FC<Props> = ({ compactUavOnly = false, overrideMap }) => {
  const containerRef = useRef<HTMLDivElement | null>(null);
  const storeMap = useTalosStore((s) => s.activeMap);
  const map = overrideMap !== undefined ? overrideMap : storeMap;
  const simState = useTalosStore((s) => s.simState);
  const catalog = useTalosStore((s) => s.catalog);
  const role = useTalosStore((s) => s.role);
  const camera3DMode = useTalosStore((s) => s.camera3DMode);
  const setCamera3DMode = useTalosStore((s) => s.setCamera3DMode);
  const selectedEntityIds = useTalosStore((s) => s.selectedEntityIds);
  const toggleSelectEntity = useTalosStore((s) => s.toggleSelectEntity);
  const activeUavId = useTalosStore((s) => s.activeUavId);
  const setActiveUavId = useTalosStore((s) => s.setActiveUavId);
  const uavThermalMode = useTalosStore((s) => s.uavThermalMode);
  const setUavThermalMode = useTalosStore((s) => s.setUavThermalMode);
  const activeFormation = useTalosStore((s) => s.activeFormation);
  const focusCoords = useTalosStore((s) => s.focusCoords);

  const effectiveMode: Camera3DMode = compactUavOnly
    ? uavThermalMode
      ? 'UAV_FLIR'
      : 'UAV_EO'
    : camera3DMode;
  const isThermal = effectiveMode === 'UAV_FLIR';

  const [uavZoomFov, setUavZoomFov] = useState(48);

  // Refs to share live state with animation loop without recreating WebGL context
  const stateRef = useRef({
    simState,
    catalog,
    map,
    role,
    effectiveMode,
    isThermal,
    selectedEntityIds,
    activeUavId,
    activeFormation,
    uavZoomFov,
  });
  stateRef.current = {
    simState,
    catalog,
    map,
    role,
    effectiveMode,
    isThermal,
    selectedEntityIds,
    activeUavId,
    activeFormation,
    uavZoomFov,
  };

  // Camera state ref for FREE / KSP_EYE look
  const camCtrlRef = useRef({
    targetX: 2000,
    targetZ: 2000,
    distance: 1150,
    yaw: -Math.PI / 4,
    pitch: 0.62,
    kspYawOffset: 0,
    kspPitchOffset: -0.05,
  });

  useEffect(() => {
    if (focusCoords && !compactUavOnly) {
      camCtrlRef.current.targetX = focusCoords.x;
      camCtrlRef.current.targetZ = focusCoords.y;
      camCtrlRef.current.distance = Math.min(camCtrlRef.current.distance, 650);
    }
  }, [focusCoords, compactUavOnly]);

  // Persistent Three.js scene objects
  const threeRef = useRef<{
    renderer?: THREE.WebGLRenderer;
    scene?: THREE.Scene;
    camera?: THREE.PerspectiveCamera;
    terrainGroup?: THREE.Group;
    terrainMesh?: THREE.Mesh;
    entitiesGroup?: THREE.Group;
    fxGroup?: THREE.Group;
    sunLight?: THREE.DirectionalLight;
    ambientLight?: THREE.AmbientLight;
    entityMeshes: Map<string, { mesh: THREE.Group; key: string }>;
  }>({ entityMeshes: new Map() });

  // 1. Initialize WebGLRenderer & Scene once
  useEffect(() => {
    const container = containerRef.current;
    if (!container) return;

    const scene = new THREE.Scene();
    scene.background = new THREE.Color(0x0c1420);
    scene.fog = new THREE.FogExp2(0x0c1420, 0.00018);

    const camera = new THREE.PerspectiveCamera(52, container.clientWidth / Math.max(1, container.clientHeight), 2, 16000);

    const renderer = new THREE.WebGLRenderer({ antialias: true, powerPreference: 'high-performance' });
    renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    renderer.setSize(container.clientWidth, container.clientHeight);
    renderer.shadowMap.enabled = true;
    renderer.shadowMap.type = THREE.PCFSoftShadowMap;
    container.innerHTML = '';
    container.appendChild(renderer.domElement);

    const ambientLight = new THREE.AmbientLight(0xbcd4f0, 0.72);
    scene.add(ambientLight);

    const sunLight = new THREE.DirectionalLight(0xfff5e0, 1.35);
    sunLight.position.set(1600, 2200, 1200);
    scene.add(sunLight);

    const terrainGroup = new THREE.Group();
    const entitiesGroup = new THREE.Group();
    const fxGroup = new THREE.Group();
    scene.add(terrainGroup, entitiesGroup, fxGroup);

    threeRef.current = {
      renderer,
      scene,
      camera,
      terrainGroup,
      entitiesGroup,
      fxGroup,
      sunLight,
      ambientLight,
      entityMeshes: new Map(),
    };

    const resizeObs = new ResizeObserver(() => {
      if (!container) return;
      const w = Math.max(10, container.clientWidth);
      const h = Math.max(10, container.clientHeight);
      camera.aspect = w / h;
      camera.updateProjectionMatrix();
      renderer.setSize(w, h);
    });
    resizeObs.observe(container);

    // Mouse interaction (drag pan/orbit, wheel zoom, click select, right-click order in 3D!)
    let isDragging = false;
    let dragBtn = 0;
    let startX = 0;
    let startY = 0;
    let lastX = 0;
    let lastY = 0;
    let moved = false;

    const raycaster = new THREE.Raycaster();
    const pointer = new THREE.Vector2();

    const onDown = (e: MouseEvent) => {
      if (compactUavOnly) return;
      isDragging = true;
      dragBtn = e.button;
      startX = lastX = e.clientX;
      startY = lastY = e.clientY;
      moved = false;
    };

    const onMove = (e: MouseEvent) => {
      if (!isDragging || compactUavOnly) return;
      const dx = e.clientX - lastX;
      const dy = e.clientY - lastY;
      lastX = e.clientX;
      lastY = e.clientY;
      if (Math.hypot(e.clientX - startX, e.clientY - startY) > 5) moved = true;

      const ctrl = camCtrlRef.current;
      const mode = stateRef.current.effectiveMode;
      if (mode === 'KSP_EYE') {
        ctrl.kspYawOffset -= dx * 0.005;
        ctrl.kspPitchOffset = Math.max(-0.5, Math.min(0.45, ctrl.kspPitchOffset - dy * 0.004));
        return;
      }

      if (dragBtn === 2 || e.shiftKey) {
        // Orbit
        ctrl.yaw -= dx * 0.006;
        ctrl.pitch = Math.max(0.12, Math.min(1.42, ctrl.pitch + dy * 0.006));
      } else if (dragBtn === 0) {
        // Pan along camera yaw
        const panScale = ctrl.distance * 0.0014;
        const cos = Math.cos(ctrl.yaw);
        const sin = Math.sin(ctrl.yaw);
        ctrl.targetX += (-dx * cos - dy * sin) * panScale;
        ctrl.targetZ += (dx * sin - dy * cos) * panScale;
        const m = stateRef.current.map;
        if (m) {
          ctrl.targetX = Math.max(0, Math.min(m.widthM, ctrl.targetX));
          ctrl.targetZ = Math.max(0, Math.min(m.heightM, ctrl.targetZ));
        }
      }
    };

    const onUp = async (e: MouseEvent) => {
      if (!isDragging || compactUavOnly) return;
      isDragging = false;
      if (moved) return;

      const rect = renderer.domElement.getBoundingClientRect();
      pointer.x = ((e.clientX - rect.left) / rect.width) * 2 - 1;
      pointer.y = -((e.clientY - rect.top) / rect.height) * 2 + 1;
      raycaster.setFromCamera(pointer, camera);

      const { selectedEntityIds: selIds, role: r, activeFormation: form } = stateRef.current;

      if (e.button === 0) {
        // Pick 3D unit
        const hits = raycaster.intersectObjects(entitiesGroup.children, true);
        if (hits.length > 0) {
          let obj: THREE.Object3D | null = hits[0].object;
          while (obj && !obj.userData?.entityId) obj = obj.parent;
          if (obj?.userData?.entityId) {
            toggleSelectEntity(obj.userData.entityId, e.ctrlKey || e.shiftKey);
            return;
          }
        }
      } else if (e.button === 2 && selIds.length > 0 && threeRef.current.terrainMesh) {
        // Right-click 3D terrain -> Move selected unit(s) right to that ridge/point!
        const hits = raycaster.intersectObject(threeRef.current.terrainMesh);
        if (hits.length > 0) {
          const p = hits[0].point;
          await api.issueOrder(
            selIds,
            { type: 'ATTACK_MOVE', targetX: p.x, targetY: p.z, formation: form },
            r
          );
        }
      }
    };

    const onWheel = (e: WheelEvent) => {
      e.preventDefault();
      if (compactUavOnly) {
        setUavZoomFov((f) => Math.max(15, Math.min(72, f + (e.deltaY > 0 ? 4 : -4))));
        return;
      }
      const ctrl = camCtrlRef.current;
      ctrl.distance = Math.max(60, Math.min(4800, ctrl.distance * (e.deltaY > 0 ? 1.12 : 0.89)));
    };

    const onContext = (e: MouseEvent) => e.preventDefault();
    renderer.domElement.addEventListener('mousedown', onDown);
    window.addEventListener('mousemove', onMove);
    window.addEventListener('mouseup', onUp);
    renderer.domElement.addEventListener('wheel', onWheel, { passive: false });
    renderer.domElement.addEventListener('contextmenu', onContext);

    // Main 60fps animation loop
    let rafId = 0;
    const animate = () => {
      rafId = requestAnimationFrame(animate);
      const st = stateRef.current;
      const m = st.map;
      const sim = st.simState;
      const thermal = st.isThermal;

      // Atmosphere & Time of Day
      if (thermal) {
        scene.background = new THREE.Color(0x090b0f);
        scene.fog = new THREE.FogExp2(0x090b0f, 0.00014);
        ambientLight.intensity = 1.1;
        sunLight.intensity = 0.25;
      } else if (sim) {
        const hrs = sim.timeOfDayHours;
        const isNight = hrs < 5.5 || hrs > 20.5;
        const isDawn = !isNight && (hrs < 7.2 || hrs > 18.8);
        if (isNight) {
          scene.background = new THREE.Color(0x070d19);
          scene.fog = new THREE.FogExp2(0x070d19, sim.weather === 'FOG' ? 0.00085 : 0.00025);
          ambientLight.intensity = 0.35;
          sunLight.intensity = 0.25;
        } else if (isDawn) {
          scene.background = new THREE.Color(0x2d3a4f);
          scene.fog = new THREE.FogExp2(0x3a4659, sim.weather === 'FOG' ? 0.0008 : 0.00022);
          ambientLight.intensity = 0.65;
          sunLight.intensity = 0.9;
        } else {
          const skyCol = sim.weather === 'FOG' ? 0x8ea0b2 : sim.weather === 'OVERCAST' ? 0x5c7085 : 0x3b6ea5;
          scene.background = new THREE.Color(skyCol);
          scene.fog = new THREE.FogExp2(skyCol, sim.weather === 'FOG' ? 0.00075 : 0.00016);
          ambientLight.intensity = 0.78;
          sunLight.intensity = sim.weather === 'CLEAR' ? 1.45 : 0.9;
        }
      }

      // Sync entities + enemy contacts
      if (sim && m) {
        const activeIds = new Set<string>();
        const tplMap = new Map<string, UnitTemplate>();
        for (const t of st.catalog.templates) tplMap.set(t.id, t);

        // Full entities
        for (const u of sim.entities) {
          if (!u.alive) continue;
          activeIds.add(u.id);
          const tpl = tplMap.get(u.templateId);
          const arch = tpl?.archetype3d || 'INFANTRY';
          const key = `${arch}_${u.faction}_${thermal ? 'T' : 'N'}`;
          let entry = threeRef.current.entityMeshes.get(u.id);
          if (!entry || entry.key !== key) {
            if (entry) entitiesGroup.remove(entry.mesh);
            const mesh = createUnitMesh(arch, u.faction, thermal, tpl?.thermalSignature ?? 0.6);
            mesh.userData = { entityId: u.id };
            entitiesGroup.add(mesh);
            entry = { mesh, key };
            threeRef.current.entityMeshes.set(u.id, entry);
          }
          entry.mesh.position.set(u.x, u.z, u.y);
          entry.mesh.rotation.y = (-u.headingDeg * Math.PI) / 180;
          const ring = entry.mesh.getObjectByName('selRing');
          if (ring) ring.visible = st.selectedEntityIds.includes(u.id);
        }

        // Fog-of-war enemy contacts (when role != EXCON)
        if (st.role !== 'EXCON') {
          for (const c of sim.contacts || []) {
            const cid = `contact_${c.entityId}`;
            activeIds.add(cid);
            const tpl = tplMap.get(c.perceivedTemplateId);
            const arch = c.perceivedArchetype3d || tpl?.archetype3d || 'INFANTRY';
            const key = `${arch}_${c.perceivedFaction}_${thermal ? 'T' : 'N'}`;
            let entry = threeRef.current.entityMeshes.get(cid);
            if (!entry || entry.key !== key) {
              if (entry) entitiesGroup.remove(entry.mesh);
              const mesh = createUnitMesh(arch, c.perceivedFaction, thermal, tpl?.thermalSignature ?? 0.65);
              mesh.userData = { entityId: c.entityId };
              entitiesGroup.add(mesh);
              entry = { mesh, key };
              threeRef.current.entityMeshes.set(cid, entry);
            }
            entry.mesh.position.set(c.x, c.z, c.y);
            entry.mesh.rotation.y = (-c.headingDeg * Math.PI) / 180;
          }
        }

        // Remove stale meshes
        for (const [id, entry] of threeRef.current.entityMeshes.entries()) {
          if (!activeIds.has(id)) {
            entitiesGroup.remove(entry.mesh);
            threeRef.current.entityMeshes.delete(id);
          }
        }

        // Rebuild ephemeral FX (projectiles + explosions + EW domes)
        while (fxGroup.children.length > 0) {
          fxGroup.remove(fxGroup.children[0]);
        }

        for (const prj of sim.projectiles || []) {
          const dot = new THREE.Mesh(
            new THREE.SphereGeometry(prj.category === 'INDIRECT_ARTILLERY' ? 4.5 : 2.2, 6, 6),
            new THREE.MeshBasicMaterial({ color: thermal ? 0xffffff : 0xfde047 })
          );
          dot.position.set(prj.x, prj.z, prj.y);
          fxGroup.add(dot);
        }

        for (const ef of sim.effects || []) {
          const age = Math.max(0, (sim.simTime - ef.createdSimTime) / Math.max(0.1, ef.durationSec));
          const alpha = Math.max(0, 1 - age);
          if (ef.type === 'EXPLOSION' || ef.type === 'MORTAR_BURST') {
            const rad = Math.max(6, ef.radiusM * (0.35 + age * 0.6));
            const exp = new THREE.Mesh(
              new THREE.SphereGeometry(rad, 10, 10),
              new THREE.MeshBasicMaterial({
                color: thermal ? 0xffffff : 0xf97316,
                transparent: true,
                opacity: alpha * 0.8,
              })
            );
            exp.position.set(ef.x, ef.z + rad * 0.25, ef.y);
            fxGroup.add(exp);
          } else if (ef.type === 'SMOKE' && !thermal) {
            const smoke = new THREE.Mesh(
              new THREE.SphereGeometry(ef.radiusM * (0.7 + age * 0.6), 8, 8),
              new THREE.MeshBasicMaterial({ color: 0x475569, transparent: true, opacity: alpha * 0.45 })
            );
            smoke.position.set(ef.x, ef.z + 12 + age * 25, ef.y);
            fxGroup.add(smoke);
          }
        }

        // EW translucent domes (non-thermal)
        if (!thermal) {
          for (const ew of sim.ewZones || []) {
            const dome = new THREE.Mesh(
              new THREE.SphereGeometry(ew.radiusM, 18, 12, 0, Math.PI * 2, 0, Math.PI / 2),
              new THREE.MeshBasicMaterial({
                color: ew.faction === 'BLUE' ? 0xa855f7 : 0xf43f5e,
                wireframe: true,
                transparent: true,
                opacity: 0.14,
              })
            );
            dome.position.set(ew.x, getElevationAt(m, ew.x, ew.y), ew.y);
            fxGroup.add(dome);
          }
        }

        // Camera positioning by mode
        const ctrl = camCtrlRef.current;
        const mode = st.effectiveMode;

        if (mode === 'UAV_EO' || mode === 'UAV_FLIR') {
          const uav =
            sim.entities.find((e) => e.id === st.activeUavId && e.alive) ||
            sim.entities.find((e) => {
              const t = tplMap.get(e.templateId);
              return e.alive && t && (t.category === 'UAV_RECON' || t.category === 'UAV_FPV');
            });
          camera.fov = st.uavZoomFov;
          camera.updateProjectionMatrix();
          if (uav) {
            camera.position.set(uav.x, uav.z - 2, uav.y);
            const lookDist = uav.currentOrder?.targetX != null ? 0 : 240;
            const lx =
              uav.currentOrder?.targetX != null
                ? uav.currentOrder.targetX
                : uav.x + Math.cos((uav.uavGimbalYawDeg * Math.PI) / 180) * lookDist;
            const ly =
              uav.currentOrder?.targetY != null
                ? uav.currentOrder.targetY
                : uav.y + Math.sin((uav.uavGimbalYawDeg * Math.PI) / 180) * lookDist;
            const lz = getElevationAt(m, lx, ly);
            camera.lookAt(lx, lz, ly);
          } else {
            camera.position.set(m.widthM * 0.5, 450, m.heightM * 0.65);
            camera.lookAt(m.widthM * 0.5, 110, m.heightM * 0.45);
          }
        } else if (mode === 'KSP_EYE') {
          camera.fov = 52;
          camera.updateProjectionMatrix();
          const unit =
            sim.entities.find((e) => e.id === st.selectedEntityIds[0] && e.alive) ||
            sim.entities.find((e) => e.alive && e.faction === 'BLUE');
          if (unit) {
            const eyeY = unit.z + 5.5;
            camera.position.set(unit.x, eyeY, unit.y);
            const lookYaw = (unit.headingDeg * Math.PI) / 180 + ctrl.kspYawOffset;
            const lookDist = 300;
            const lx = unit.x + Math.cos(lookYaw) * lookDist;
            const ly = unit.y + Math.sin(lookYaw) * lookDist;
            const lz = eyeY + Math.sin(ctrl.kspPitchOffset) * lookDist;
            camera.lookAt(lx, lz, ly);
          }
        } else if (mode === 'FOLLOW') {
          camera.fov = 52;
          camera.updateProjectionMatrix();
          const unit = sim.entities.find((e) => e.id === st.selectedEntityIds[0] && e.alive);
          if (unit) {
            const rad = (unit.headingDeg * Math.PI) / 180;
            camera.position.set(unit.x - Math.cos(rad) * 85, unit.z + 42, unit.y - Math.sin(rad) * 85);
            camera.lookAt(unit.x + Math.cos(rad) * 60, unit.z + 6, unit.y + Math.sin(rad) * 60);
          }
        } else {
          // FREE tactical camera
          camera.fov = 52;
          camera.updateProjectionMatrix();
          const groundY = getElevationAt(m, ctrl.targetX, ctrl.targetZ);
          const cx = ctrl.targetX + Math.sin(ctrl.yaw) * Math.cos(ctrl.pitch) * ctrl.distance;
          const cy = groundY + Math.sin(ctrl.pitch) * ctrl.distance;
          const cz = ctrl.targetZ + Math.cos(ctrl.yaw) * Math.cos(ctrl.pitch) * ctrl.distance;
          camera.position.set(cx, Math.max(groundY + 12, cy), cz);
          camera.lookAt(ctrl.targetX, groundY, ctrl.targetZ);
        }
      }

      renderer.render(scene, camera);
    };
    rafId = requestAnimationFrame(animate);

    return () => {
      cancelAnimationFrame(rafId);
      resizeObs.disconnect();
      renderer.domElement.removeEventListener('mousedown', onDown);
      window.removeEventListener('mousemove', onMove);
      window.removeEventListener('mouseup', onUp);
      renderer.domElement.removeEventListener('wheel', onWheel);
      renderer.domElement.removeEventListener('contextmenu', onContext);
      renderer.dispose();
    };
  }, [compactUavOnly, toggleSelectEntity]);

  // 2. Rebuild Terrain Mesh, Instanced Forests & Buildings whenever map or thermal mode changes
  useEffect(() => {
    const { terrainGroup } = threeRef.current;
    if (!terrainGroup || !map || !map.elevations?.length) return;

    while (terrainGroup.children.length > 0) {
      const child = terrainGroup.children[0];
      terrainGroup.remove(child);
      if ((child as THREE.Mesh).geometry) (child as THREE.Mesh).geometry.dispose();
    }

    const gw = map.gridWidth;
    const gh = map.gridHeight;
    const widthM = map.widthM;
    const heightM = map.heightM;

    const geom = new THREE.PlaneGeometry(widthM, heightM, gw - 1, gh - 1);
    geom.rotateX(-Math.PI / 2);

    const pos = geom.attributes.position;
    const colors = new Float32Array(pos.count * 3);
    const col = new THREE.Color();

    let minE = Infinity,
      maxE = -Infinity;
    for (let i = 0; i < map.elevations.length; i++) {
      if (map.elevations[i] < minE) minE = map.elevations[i];
      if (map.elevations[i] > maxE) maxE = map.elevations[i];
    }
    const spanE = Math.max(1, maxE - minE);

    for (let gy = 0; gy < gh; gy++) {
      for (let gx = 0; gx < gw; gx++) {
        const idx = gy * gw + gx;
        const elev = map.elevations[idx] ?? 100;
        // Shift PlaneGeometry centered at 0 to [0..widthM, 0..heightM]
        pos.setXYZ(idx, gx * map.cellSizeM, elev, gy * map.cellSizeM);

        const sCode = map.surfaces[idx] ?? 0;
        if (isThermal) {
          const shade = sCode === 3 ? 0.04 : sCode === 1 ? 0.16 : 0.07 + ((elev - minE) / spanE) * 0.08;
          col.setRGB(shade, shade * 1.04, shade * 1.08);
        } else {
          col.setHex(SURFACE_COLORS_3D[sCode] ?? SURFACE_COLORS_3D[0]);
          const tint = 0.86 + ((elev - minE) / spanE) * 0.26;
          col.multiplyScalar(tint);
        }
        colors[idx * 3] = col.r;
        colors[idx * 3 + 1] = col.g;
        colors[idx * 3 + 2] = col.b;
      }
    }
    geom.setAttribute('color', new THREE.BufferAttribute(colors, 3));
    geom.computeVertexNormals();

    const mat = isThermal
      ? new THREE.MeshBasicMaterial({ vertexColors: true })
      : new THREE.MeshStandardMaterial({ vertexColors: true, roughness: 0.92, metalness: 0.04, flatShading: false });
    const terrainMesh = new THREE.Mesh(geom, mat);
    terrainGroup.add(terrainMesh);
    threeRef.current.terrainMesh = terrainMesh;

    // Instanced 3D Forest Trees on FOREST surface cells!
    const treePositions: [number, number, number, number][] = [];
    for (let gy = 0; gy < gh; gy++) {
      for (let gx = 0; gx < gw; gx++) {
        if (map.surfaces[gy * gw + gx] === 2) {
          // 2 trees per forest cell (deterministic jitter)
          for (let k = 0; k < 2; k++) {
            const hash = Math.sin(gx * 127.1 + gy * 311.7 + k * 74.7) * 43758.5453;
            const r1 = hash - Math.floor(hash);
            const hash2 = Math.sin(gx * 269.5 + gy * 183.3 + k * 31.1) * 43758.5453;
            const r2 = hash2 - Math.floor(hash2);
            const wx = (gx + (r1 - 0.5) * 0.9) * map.cellSizeM;
            const wy = (gy + (r2 - 0.5) * 0.9) * map.cellSizeM;
            const wz = getElevationAt(map, wx, wy);
            treePositions.push([wx, wz, wy, 0.8 + r1 * 0.65]);
          }
        }
      }
    }

    if (treePositions.length > 0) {
      const coneGeom = new THREE.ConeGeometry(7.5, 17, 6);
      const treeMat = isThermal
        ? new THREE.MeshBasicMaterial({ color: 0x20252d })
        : new THREE.MeshStandardMaterial({ color: 0x1d4026, roughness: 0.9 });
      const inst = new THREE.InstancedMesh(coneGeom, treeMat, treePositions.length);
      const dummy = new THREE.Object3D();
      treePositions.forEach(([x, y, z, sc], i) => {
        dummy.position.set(x, y + 8.5 * sc, z);
        dummy.scale.set(sc, sc, sc);
        dummy.updateMatrix();
        inst.setMatrixAt(i, dummy.matrix);
      });
      inst.instanceMatrix.needsUpdate = true;
      terrainGroup.add(inst);
    }

    // 3D Buildings (Houses, Warehouses, Observation Towers, Checkpoints, Bunkers)
    for (const b of map.buildings || []) {
      const bz = getElevationAt(map, b.x, b.y);
      const bColor = isThermal
        ? 0x3b424d
        : b.kind === 'CHECKPOINT'
          ? 0xd97706
          : b.kind === 'TOWER'
            ? 0x64748b
            : b.kind === 'BUNKER'
              ? 0x57534e
              : 0xcbd5e1;
      const bMat = isThermal
        ? new THREE.MeshBasicMaterial({ color: bColor })
        : new THREE.MeshStandardMaterial({ color: bColor, roughness: 0.8 });
      const mesh = new THREE.Mesh(new THREE.BoxGeometry(b.widthM, b.heightM, b.lengthM), bMat);
      mesh.position.set(b.x, bz + b.heightM / 2, b.y);
      mesh.rotation.y = (-b.rotationDeg * Math.PI) / 180;
      terrainGroup.add(mesh);

      if (!isThermal && b.kind === 'HOUSE') {
        const roof = new THREE.Mesh(
          new THREE.ConeGeometry(Math.max(b.widthM, b.lengthM) * 0.72, 3.8, 4),
          new THREE.MeshStandardMaterial({ color: 0x7c2d12, roughness: 0.85 })
        );
        roof.position.set(b.x, bz + b.heightM + 1.9, b.y);
        roof.rotation.y = Math.PI / 4 + (-b.rotationDeg * Math.PI) / 180;
        terrainGroup.add(roof);
      }
    }

    // Center free camera on new map
    if (camCtrlRef.current.targetX === 2000 && map.widthM !== 4000) {
      camCtrlRef.current.targetX = map.widthM / 2;
      camCtrlRef.current.targetZ = map.heightM / 2;
    }
  }, [map, isThermal]);

  const uavList = (simState?.entities || []).filter((e) => {
    const t = catalog.templates.find((x) => x.id === e.templateId);
    return e.alive && t && (t.category === 'UAV_RECON' || t.category === 'UAV_FPV');
  });
  const activeUav = uavList.find((u) => u.id === activeUavId) || uavList[0] || null;

  return (
    <div className="relative w-full h-full bg-[#1b1c1f] overflow-hidden">
      <div ref={containerRef} className="w-full h-full" />

      {/* Unified Minimalist Gray 3D Mode + UAV Selector Bar */}
      {!compactUavOnly && (
        <div className="absolute top-2 left-2 right-2 flex flex-wrap items-center justify-between gap-1.5 pointer-events-none">
          <div className="pointer-events-auto flex flex-wrap items-center gap-0.5 bg-[#202226]/90 rounded p-1">
            {(
              [
                ['FREE', 'Вільна 3D'],
                ['KSP_EYE', 'КСП'],
                ['FOLLOW', 'Супровід'],
                ['UAV_EO', 'БПЛА EO'],
                ['UAV_FLIR', 'БПЛА FLIR'],
              ] as [Camera3DMode, string][]
            ).map(([m, lbl]) => (
              <button
                key={m}
                onClick={() => setCamera3DMode(m)}
                className={`px-2 py-0.5 rounded text-[11px] font-medium whitespace-nowrap transition-colors ${
                  camera3DMode === m
                    ? 'bg-[#42464f] text-white'
                    : 'text-neutral-400 hover:text-neutral-200 hover:bg-[#2d3036]'
                }`}
              >
                {lbl}
              </button>
            ))}
          </div>

          {(effectiveMode === 'UAV_EO' || effectiveMode === 'UAV_FLIR') && (
            <div className="pointer-events-auto flex items-center gap-1.5 bg-[#202226]/90 rounded px-2 py-1 text-[11px] font-mono">
              {uavList.length > 0 ? (
                <select
                  value={activeUav?.id || ''}
                  onChange={(e) => setActiveUavId(e.target.value)}
                  className="bg-[#2c2f35] rounded px-1.5 py-0.5 text-[11px] text-neutral-200 max-w-[160px] focus:outline-none"
                >
                  {uavList.map((u) => (
                    <option key={u.id} value={u.id} className="bg-[#232529]">
                      {u.callsign}
                    </option>
                  ))}
                </select>
              ) : (
                <span className="text-neutral-400">Немає активних БПЛА</span>
              )}
            </div>
          )}
        </div>
      )}

      {/* UAV HUD & Compact PiP selector */}
      {(effectiveMode === 'UAV_EO' || effectiveMode === 'UAV_FLIR') && (
        <>
          <div className="pointer-events-none absolute inset-0 flex items-center justify-center">
            <div className="relative w-24 h-24 text-neutral-200/70">
              <div className="absolute top-1/2 left-0 w-7 h-[1.5px] bg-current" />
              <div className="absolute top-1/2 right-0 w-7 h-[1.5px] bg-current" />
              <div className="absolute left-1/2 top-0 h-7 w-[1.5px] bg-current" />
              <div className="absolute left-1/2 bottom-0 h-7 w-[1.5px] bg-current" />
              <div className="absolute inset-4 border border-current/35 rounded-sm" />
            </div>
          </div>

          {activeUav?.underEwJamming && (
            <div className="pointer-events-none absolute inset-0 bg-black/35 flex items-center justify-center">
              <div className="px-3 py-1 bg-[#382729] text-[#e8b4b8] font-mono text-xs font-semibold rounded">
                РЕБ: перешкоди каналу відео / GNSS
              </div>
            </div>
          )}

          {compactUavOnly && (
            <div className="absolute top-2 right-2 flex items-center gap-1.5 bg-[#202226]/90 rounded px-2 py-1 text-[11px] font-mono">
              {uavList.length > 0 && (
                <select
                  value={activeUav?.id || ''}
                  onChange={(e) => setActiveUavId(e.target.value)}
                  className="bg-[#2c2f35] rounded px-1.5 py-0.5 text-[11px] text-neutral-200 max-w-[150px] focus:outline-none"
                >
                  {uavList.map((u) => (
                    <option key={u.id} value={u.id} className="bg-[#232529]">
                      {u.callsign}
                    </option>
                  ))}
                </select>
              )}
              <button
                onClick={() => setUavThermalMode(!uavThermalMode)}
                className={`px-2 py-0.5 rounded font-medium ${
                  uavThermalMode ? 'bg-[#d8dade] text-[#18191c]' : 'bg-[#2c2f35] text-neutral-200'
                }`}
              >
                {uavThermalMode ? 'FLIR' : 'EO'}
              </button>
            </div>
          )}

          {activeUav && (
            <div className="pointer-events-none absolute bottom-2 left-2 right-2 flex justify-between px-2.5 py-1 rounded bg-[#202226]/85 font-mono text-[10px] text-neutral-300">
              <span>
                {isThermal ? 'FLIR WHOT' : 'EO OPTIC'} | ALT:{Math.round(activeUav.z)}м | SPD:
                {Math.round(activeUav.speedMs * 3.6)}км/г | HDG:{Math.round(((activeUav.headingDeg % 360) + 360) % 360)}°
              </span>
              <span>
                BAT:{Math.round(activeUav.batteryPct)}% | FOV:{uavZoomFov}°
              </span>
            </div>
          )}
        </>
      )}

      {!compactUavOnly && effectiveMode === 'FREE' && (
        <div className="pointer-events-none absolute bottom-2 left-2 px-2 py-1 rounded bg-[#202226]/80 text-[10px] text-neutral-400">
          ЛКМ-тягнути: панорама • ПКМ-тягнути: орбіта • Колесо: зум • ПКМ: наказ
        </div>
      )}
    </div>
  );
};
