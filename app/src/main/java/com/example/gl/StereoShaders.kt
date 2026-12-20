package com.example.gl

/**
 * Custom GLSL ES shaders for StereoView.
 *
 * Uses GLSL ES 1.00 syntax with OES_EGL_image_external so hardware-decoded
 * video frames via SurfaceTexture render reliably on both GLES 3.0 and GLES 2.0
 * Android GPUs and emulators.
 *
 * Texture Lifecycle & CORS note:
 * - External video textures (samplerExternalOES) are backed by Android SurfaceTexture
 *   buffers rather than CPU glTexImage2D uploads, giving zero-copy frame updates.
 * - Remote HTTPS/HTTP video streams must serve valid headers and codecs supported
 *   by MediaCodec (H.264/HEVC MP4, HLS). For web-equivalent WebGL2 ports, remote
 *   origins must send `Access-Control-Allow-Origin` and `<video crossorigin="anonymous">`.
 */
object StereoShaders {

    const val VERTEX_SHADER = """
        attribute vec2 aPosition;
        varying vec2 vScreenUv;
        void main() {
            vScreenUv = aPosition * 0.5 + 0.5;
            gl_Position = vec4(aPosition, 0.0, 1.0);
        }
    """

    /**
     * Video rendering fragment shader supporting:
     * - Side-by-Side (0), Over-Under (1), Dual Independent Streams (2), 2D+Depth (3)
     * - Viewing Modes: Parallel (0), Cross-Eyed (1), Mono 2D (2), Anaglyph R/C (3)
     * - Horizontal parallax shift with strict edge clamping
     * - Vertical Y alignment offset & camera rig roll rotation
     * - Per-eye scale & center-to-center inter-ocular gap
     * - Feathered stereo window edge vignette mask
     * - Experimental 2D-to-3D depth warping with 3-tap disocclusion hole blending
     */
    const val VIDEO_FRAGMENT_SHADER = """
        #extension GL_OES_EGL_image_external : require
        precision mediump float;

        varying vec2 vScreenUv;

        uniform samplerExternalOES uTexLeft;
        uniform samplerExternalOES uTexRight;
        uniform mat4 uLeftTexMatrix;
        uniform mat4 uRightTexMatrix;

        uniform int uViewingMode;   // 0=Parallel, 1=Cross-Eyed, 2=Mono, 3=Anaglyph
        uniform int uSourceFormat;  // 0=SBS, 1=OU, 2=Dual, 3=2D+Depth
        uniform float uParallax;
        uniform float uVerticalOffset;
        uniform float uRollRad;
        uniform float uEyeScale;
        uniform float uEyeGap;
        uniform float uVignette;
        uniform float uDepthStrength;
        uniform float uViewportAspect;
        uniform float uVideoAspect;
        uniform int uAspectLock;
        uniform vec3 uSurroundColor;

        vec2 rotate2D(vec2 uv, float angle) {
            float c = cos(angle);
            float s = sin(angle);
            vec2 d = uv - 0.5;
            return vec2(d.x * c - d.y * s, d.x * s + d.y * c) + 0.5;
        }

        // Fit UV inside a given viewport aspect with optional aspect lock.
        vec2 fitEyeUv(vec2 localUv, float eyeViewportAspect) {
            vec2 centered = localUv - 0.5;
            if (uAspectLock == 1 && uVideoAspect > 0.01 && eyeViewportAspect > 0.01) {
                if (eyeViewportAspect > uVideoAspect) {
                    centered.x *= (eyeViewportAspect / uVideoAspect);
                } else {
                    centered.y *= (uVideoAspect / eyeViewportAspect);
                }
            }
            centered /= max(uEyeScale, 0.25);
            return centered + 0.5;
        }

        // Sample source color for left (eyeIndex=0) or right (eyeIndex=1).
        vec3 sampleEye(int eyeIndex, vec2 uv) {
            float shift = (eyeIndex == 0) ? -uParallax : uParallax;
            vec2 adj = rotate2D(uv, (eyeIndex == 0) ? uRollRad : -uRollRad);
            adj.x += shift;
            adj.y += (eyeIndex == 0) ? uVerticalOffset : -uVerticalOffset;
            adj = clamp(adj, vec2(0.002), vec2(0.998));

            if (uSourceFormat == 0) {
                // Single Side-by-Side: Left [0.0..0.5], Right [0.5..1.0]
                float uMin = (eyeIndex == 0) ? 0.002 : 0.502;
                float uMax = (eyeIndex == 0) ? 0.498 : 0.998;
                vec2 sbsUv = vec2(mix(uMin, uMax, adj.x), adj.y);
                vec2 tx = (uLeftTexMatrix * vec4(sbsUv, 0.0, 1.0)).xy;
                return texture2D(uTexLeft, tx).rgb;
            } else if (uSourceFormat == 1) {
                // Single Over-Under: Top=Left [0.5..1.0], Bottom=Right [0.0..0.5]
                float vMin = (eyeIndex == 0) ? 0.502 : 0.002;
                float vMax = (eyeIndex == 0) ? 0.998 : 0.498;
                vec2 ouUv = vec2(adj.x, mix(vMin, vMax, adj.y));
                vec2 tx = (uLeftTexMatrix * vec4(ouUv, 0.0, 1.0)).xy;
                return texture2D(uTexLeft, tx).rgb;
            } else if (uSourceFormat == 2) {
                // Dual Independent Streams
                if (eyeIndex == 0) {
                    vec2 tx = (uLeftTexMatrix * vec4(adj, 0.0, 1.0)).xy;
                    return texture2D(uTexLeft, tx).rgb;
                } else {
                    vec2 tx = (uRightTexMatrix * vec4(adj, 0.0, 1.0)).xy;
                    return texture2D(uTexRight, tx).rgb;
                }
            } else {
                // 2D + Depth Map horizontal warp with 3-tap disocclusion blending
                vec2 dTx0 = (uRightTexMatrix * vec4(adj, 0.0, 1.0)).xy;
                vec2 dTxL = (uRightTexMatrix * vec4(clamp(adj + vec2(-0.008, 0.0), 0.0, 1.0), 0.0, 1.0)).xy;
                vec2 dTxR = (uRightTexMatrix * vec4(clamp(adj + vec2(0.008, 0.0), 0.0, 1.0), 0.0, 1.0)).xy;
                float d0 = dot(texture2D(uTexRight, dTx0).rgb, vec3(0.299, 0.587, 0.114));
                float dL = dot(texture2D(uTexRight, dTxL).rgb, vec3(0.299, 0.587, 0.114));
                float dR = dot(texture2D(uTexRight, dTxR).rgb, vec3(0.299, 0.587, 0.114));
                float smoothDepth = d0 * 0.5 + (dL + dR) * 0.25;
                float eyeSign = (eyeIndex == 0) ? -1.0 : 1.0;
                float warp = (smoothDepth - 0.5) * uDepthStrength * eyeSign;
                vec2 warped = clamp(vec2(adj.x + warp, adj.y), 0.002, 0.998);
                vec2 cTx = (uLeftTexMatrix * vec4(warped, 0.0, 1.0)).xy;
                vec3 colMain = texture2D(uTexLeft, cTx).rgb;
                // Blend neighbor on steep depth discontinuities to soften tears
                float edge = abs(dR - dL);
                if (edge > 0.18) {
                    vec2 fillUv = clamp(vec2(adj.x + warp * 0.35, adj.y), 0.002, 0.998);
                    vec3 colFill = texture2D(uTexLeft, (uLeftTexMatrix * vec4(fillUv, 0.0, 1.0)).xy).rgb;
                    colMain = mix(colMain, colFill, clamp((edge - 0.18) * 2.2, 0.0, 0.65));
                }
                return colMain;
            }
        }

        // Soft feathered stereo window border mask to prevent harsh edge clipping.
        float windowMask(vec2 uv) {
            float feather = max(0.006, uVignette * 0.18);
            float mx = smoothstep(0.0, feather, uv.x) * smoothstep(0.0, feather, 1.0 - uv.x);
            float my = smoothstep(0.0, feather, uv.y) * smoothstep(0.0, feather, 1.0 - uv.y);
            float m = mx * my;
            // Subtle radial optical falloff
            vec2 d = (uv - 0.5) * 2.0;
            float radial = 1.0 - uVignette * 0.35 * smoothstep(0.55, 1.45, length(d));
            return m * radial;
        }

        void main() {
            vec2 screen = vScreenUv;

            if (uViewingMode == 2) {
                // Mono 2D single eye centered
                vec2 uv = fitEyeUv(screen, uViewportAspect);
                if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) {
                    gl_FragColor = vec4(uSurroundColor, 1.0);
                    return;
                }
                vec3 col = sampleEye(0, uv);
                float mask = windowMask(uv);
                gl_FragColor = vec4(mix(uSurroundColor, col, mask), 1.0);
                return;
            }

            if (uViewingMode == 3) {
                // Red/Cyan Anaglyph diagnostic mode
                vec2 uv = fitEyeUv(screen, uViewportAspect);
                if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) {
                    gl_FragColor = vec4(uSurroundColor, 1.0);
                    return;
                }
                vec3 leftCol = sampleEye(0, uv);
                vec3 rightCol = sampleEye(1, uv);
                vec3 ana = vec3(leftCol.r, rightCol.g, rightCol.b);
                float mask = windowMask(uv);
                gl_FragColor = vec4(mix(uSurroundColor, ana, mask), 1.0);
                return;
            }

            // Side-by-side stereo presentation (Parallel or Cross-Eyed)
            float halfGap = clamp(uEyeGap * 0.5, 0.0, 0.14);
            float leftEnd = 0.5 - halfGap;
            float rightStart = 0.5 + halfGap;

            if (screen.x > leftEnd && screen.x < rightStart) {
                gl_FragColor = vec4(uSurroundColor, 1.0);
                return;
            }

            bool isLeftPanel = screen.x <= leftEnd;
            float panelWidth = max(0.1, leftEnd);
            vec2 localUv;
            if (isLeftPanel) {
                localUv = vec2(screen.x / panelWidth, screen.y);
            } else {
                localUv = vec2((screen.x - rightStart) / panelWidth, screen.y);
            }

            float eyeViewportAspect = uViewportAspect * panelWidth;
            vec2 eyeUv = fitEyeUv(localUv, eyeViewportAspect);

            if (eyeUv.x < 0.0 || eyeUv.x > 1.0 || eyeUv.y < 0.0 || eyeUv.y > 1.0) {
                gl_FragColor = vec4(uSurroundColor, 1.0);
                return;
            }

            int sampleIndex = isLeftPanel ? 0 : 1;
            if (uViewingMode == 1) {
                // Cross-Eyed swaps L and R panels
                sampleIndex = isLeftPanel ? 1 : 0;
            }

            vec3 col = sampleEye(sampleIndex, eyeUv);
            float mask = windowMask(eyeUv);
            gl_FragColor = vec4(mix(uSurroundColor, col, mask), 1.0);
        }
    """

    /**
     * Procedural real-time Stereoscopic 3D Demo Shader.
     * Renders true mathematically separated left/right binocular views for 3 scenes:
     *   0 = Optical Ring Tunnel (receding grid corridor + floating multi-depth spheres)
     *   1 = Twilight Depth Planes (layered mountain ridges + floating amber lantern orbs)
     *   2 = Fusion Calibration Lab (5 discrete depth-plane discs + alignment bars)
     */
    const val DEMO_FRAGMENT_SHADER = """
        precision mediump float;

        varying vec2 vScreenUv;

        uniform float uTime;
        uniform int uDemoScene;     // 0=Tunnel, 1=Horizon, 2=Calibration
        uniform int uViewingMode;   // 0=Parallel, 1=Cross-Eyed, 2=Mono, 3=Anaglyph
        uniform float uParallax;
        uniform float uVerticalOffset;
        uniform float uRollRad;
        uniform float uEyeScale;
        uniform float uEyeGap;
        uniform float uVignette;
        uniform float uViewportAspect;
        uniform int uAspectLock;
        uniform vec3 uSurroundColor;

        vec2 rotate2D(vec2 uv, float angle) {
            float c = cos(angle);
            float s = sin(angle);
            vec2 d = uv - 0.5;
            return vec2(d.x * c - d.y * s, d.x * s + d.y * c) + 0.5;
        }

        vec2 fitEyeUv(vec2 localUv, float eyeViewportAspect) {
            vec2 centered = localUv - 0.5;
            float targetAspect = 1.3333;
            if (uAspectLock == 1 && eyeViewportAspect > 0.01) {
                if (eyeViewportAspect > targetAspect) {
                    centered.x *= (eyeViewportAspect / targetAspect);
                } else {
                    centered.y *= (targetAspect / eyeViewportAspect);
                }
            }
            centered /= max(uEyeScale, 0.25);
            return centered + 0.5;
        }

        // Helper for glowing 3D sphere billboard with real binocular disparity
        vec3 addStereoSphere(vec3 baseCol, vec2 p, float eyeSign, vec3 pos, float radius, vec3 tint) {
            float z = max(1.15, pos.z);
            float projScale = 1.0 / z;
            // Disparity: closer objects shift strongly horizontally between eyes
            float disp = (0.145 / z) - 0.042;
            vec2 sp = vec2(pos.x * projScale + eyeSign * disp, pos.y * projScale);
            float r = radius * projScale;
            vec2 d = p - sp;
            float dist = length(d);
            // Soft outer halo
            float glow = exp(-dist * dist / (r * r * 2.8)) * 0.45;
            baseCol += tint * glow;
            if (dist < r) {
                float nz = sqrt(max(0.0, 1.0 - dot(d / r, d / r)));
                vec3 n = normalize(vec3(d / r, nz));
                vec3 light = normalize(vec3(-0.45, 0.65, 0.72));
                float diff = max(0.12, dot(n, light));
                float spec = pow(max(0.0, dot(reflect(-light, n), vec3(0.0, 0.0, 1.0))), 24.0);
                float rim = pow(1.0 - nz, 2.2);
                vec3 sphereCol = tint * diff * 0.9 + vec3(0.95) * spec * 0.85 + tint * rim * 0.9;
                baseCol = mix(baseCol, sphereCol, smoothstep(r, r * 0.88, dist));
            }
            return baseCol;
        }

        vec3 renderSceneTunnel(vec2 uv, float eyeSign) {
            vec2 p = (uv - 0.5) * vec2(2.6, 2.0);
            float t = uTime;

            vec3 bg = mix(vec3(0.02, 0.03, 0.055), vec3(0.04, 0.08, 0.14), clamp(1.0 - length(p) * 0.55, 0.0, 1.0));

            // Receding architectural tunnel grid with stereo eye offset
            vec2 tun = p + vec2(eyeSign * 0.045, 0.0);
            float angle = atan(tun.y, tun.x);
            float r = max(0.08, length(tun));
            float z = 1.1 / r;
            float movingZ = z + t * 1.15;
            float ring = smoothstep(0.90, 0.99, abs(sin(movingZ * 2.4)));
            float spokes = smoothstep(0.94, 0.995, abs(sin(angle * 4.0)));
            float fade = smoothstep(0.08, 0.65, r);
            vec3 gridCol = mix(vec3(0.10, 0.45, 0.72), vec3(0.22, 0.74, 0.97), ring) * (ring * 0.7 + spokes * 0.25) * fade;
            bg += gridCol;

            // Central horizon glow
            float core = exp(-length(p + vec2(eyeSign * 0.015, 0.0)) * 3.8);
            bg += vec3(0.12, 0.46, 0.72) * core * 0.65;

            // Orbiting spheres at distinct stereoscopic depths (back to front)
            for (int i = 0; i < 6; i++) {
                float fi = float(i);
                float phase = t * (0.45 + fi * 0.05) + fi * 1.047;
                float zDepth = 2.6 - mod(fi * 0.34 + t * 0.22, 1.45);
                vec3 pos = vec3(cos(phase) * 0.95, sin(phase * 1.2) * 0.55, zDepth);
                vec3 col = (mod(fi, 2.0) < 0.5) ? vec3(0.22, 0.74, 0.97) : vec3(0.96, 0.62, 0.05);
                bg = addStereoSphere(bg, p, eyeSign, pos, 0.24, col);
            }

            // Hero floating pop-out center crystal orb
            vec3 heroPos = vec3(sin(t * 0.55) * 0.16, cos(t * 0.42) * 0.10, 1.38 + sin(t * 0.7) * 0.18);
            bg = addStereoSphere(bg, p, eyeSign, heroPos, 0.23, vec3(0.35, 0.85, 1.0));

            return bg;
        }

        vec3 renderSceneHorizon(vec2 uv, float eyeSign) {
            vec2 p = (uv - 0.5) * vec2(2.6, 2.0);
            float t = uTime;

            // Twilight sky gradient
            float skyT = clamp((p.y + 1.0) * 0.5, 0.0, 1.0);
            vec3 col = mix(vec3(0.05, 0.07, 0.13), vec3(0.14, 0.17, 0.30), smoothstep(0.35, 0.95, skyT));
            // Subtle warm amber sunset band near horizon
            float band = exp(-pow((p.y - 0.16) * 4.2, 2.0));
            col += vec3(0.85, 0.48, 0.12) * band * 0.45;

            // Distant sun disc with tiny infinity disparity
            vec2 sunPos = vec2(0.05 + eyeSign * 0.004, 0.22);
            float sunD = length(p - sunPos);
            col += vec3(1.0, 0.68, 0.22) * exp(-sunD * 5.0) * 0.8;
            col = mix(col, vec3(1.0, 0.92, 0.72), smoothstep(0.16, 0.13, sunD));

            // 4 layered alpine mountain ridges with increasing stereoscopic parallax
            for (int l = 0; l < 4; l++) {
                float fl = float(l);
                float depthShift = eyeSign * (0.014 + fl * 0.028);
                float px = p.x + depthShift + t * (0.03 + fl * 0.035);
                float ridge = -0.05 - fl * 0.20
                    + sin(px * (1.8 + fl * 0.7) + fl * 2.1) * (0.20 - fl * 0.02)
                    + sin(px * (4.1 + fl * 1.1) + fl * 0.7) * 0.075;
                if (p.y < ridge) {
                    vec3 mCol = mix(vec3(0.18, 0.24, 0.38), vec3(0.03, 0.05, 0.08), fl / 3.0);
                    float edge = smoothstep(0.035, 0.0, ridge - p.y);
                    mCol += mix(vec3(0.95, 0.56, 0.12), vec3(0.22, 0.74, 0.97), fl / 3.0) * edge * 0.45;
                    col = mCol;
                }
            }

            // Floating foreground parallax lanterns
            for (int i = 0; i < 4; i++) {
                float fi = float(i);
                float lx = sin(t * 0.35 + fi * 1.7) * 0.95;
                float ly = -0.15 + cos(t * 0.48 + fi * 2.1) * 0.38;
                float lz = 1.25 + fi * 0.28;
                col = addStereoSphere(col, p, eyeSign, vec3(lx, ly, lz), 0.12, vec3(0.98, 0.68, 0.16));
            }
            return col;
        }

        vec3 renderSceneCalibration(vec2 uv, float eyeSign) {
            vec2 p = (uv - 0.5) * vec2(2.6, 2.0);
            float t = uTime;

            vec3 col = vec3(0.028, 0.036, 0.054);

            // Background precision reference grid (zero disparity)
            vec2 g = abs(fract(p * 3.0 - 0.5) - 0.5) / 0.025;
            float line = 1.0 - min(min(g.x, g.y), 1.0);
            col += vec3(0.10, 0.18, 0.28) * line * 0.55;

            // Stereo window frame rectangle (zero plane)
            vec2 frameD = abs(p) - vec2(1.08, 0.78);
            float frameLine = smoothstep(0.022, 0.008, abs(max(frameD.x, frameD.y)));
            col += vec3(0.22, 0.74, 0.97) * frameLine * 0.65;

            // Five floating calibration spheres at progressive depths
            for (int i = -2; i <= 2; i++) {
                float fi = float(i);
                float xPos = fi * 0.42;
                float zDepth = 1.85 + fi * 0.28 + sin(t * 0.8 + fi) * 0.08;
                vec3 tint = (i == 0) ? vec3(0.95, 0.98, 1.0)
                    : ((i < 0) ? vec3(0.22, 0.74, 0.97) : vec3(0.96, 0.62, 0.05));
                col = addStereoSphere(col, p, eyeSign, vec3(xPos, 0.0, zDepth), 0.22, tint);
            }

            // Vertical stereo disparity test ticks
            float pulse = sin(t * 1.4) * 0.03;
            vec3 topMarker = vec3(pulse, 0.52, 1.38);
            vec3 botMarker = vec3(-pulse, -0.52, 2.15);
            col = addStereoSphere(col, p, eyeSign, topMarker, 0.13, vec3(0.22, 0.88, 0.99));
            col = addStereoSphere(col, p, eyeSign, botMarker, 0.13, vec3(0.98, 0.65, 0.12));

            return col;
        }

        vec3 sampleDemoEye(int eyeIndex, vec2 uv) {
            float eyeSign = (eyeIndex == 0) ? -1.0 : 1.0;
            vec2 adj = rotate2D(uv, (eyeIndex == 0) ? uRollRad : -uRollRad);
            adj.x += (eyeIndex == 0) ? -uParallax : uParallax;
            adj.y += (eyeIndex == 0) ? uVerticalOffset : -uVerticalOffset;
            adj = clamp(adj, vec2(0.0), vec2(1.0));

            if (uDemoScene == 0) {
                return renderSceneTunnel(adj, eyeSign);
            } else if (uDemoScene == 1) {
                return renderSceneHorizon(adj, eyeSign);
            } else {
                return renderSceneCalibration(adj, eyeSign);
            }
        }

        float windowMask(vec2 uv) {
            float feather = max(0.008, uVignette * 0.20);
            float mx = smoothstep(0.0, feather, uv.x) * smoothstep(0.0, feather, 1.0 - uv.x);
            float my = smoothstep(0.0, feather, uv.y) * smoothstep(0.0, feather, 1.0 - uv.y);
            vec2 d = (uv - 0.5) * 2.0;
            float radial = 1.0 - uVignette * 0.32 * smoothstep(0.58, 1.48, length(d));
            return mx * my * radial;
        }

        void main() {
            vec2 screen = vScreenUv;

            if (uViewingMode == 2) {
                vec2 uv = fitEyeUv(screen, uViewportAspect);
                if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) {
                    gl_FragColor = vec4(uSurroundColor, 1.0);
                    return;
                }
                vec3 col = sampleDemoEye(0, uv);
                gl_FragColor = vec4(mix(uSurroundColor, col, windowMask(uv)), 1.0);
                return;
            }

            if (uViewingMode == 3) {
                vec2 uv = fitEyeUv(screen, uViewportAspect);
                if (uv.x < 0.0 || uv.x > 1.0 || uv.y < 0.0 || uv.y > 1.0) {
                    gl_FragColor = vec4(uSurroundColor, 1.0);
                    return;
                }
                vec3 lCol = sampleDemoEye(0, uv);
                vec3 rCol = sampleDemoEye(1, uv);
                vec3 ana = vec3(lCol.r, rCol.g, rCol.b);
                gl_FragColor = vec4(mix(uSurroundColor, ana, windowMask(uv)), 1.0);
                return;
            }

            float halfGap = clamp(uEyeGap * 0.5, 0.0, 0.14);
            float leftEnd = 0.5 - halfGap;
            float rightStart = 0.5 + halfGap;

            if (screen.x > leftEnd && screen.x < rightStart) {
                gl_FragColor = vec4(uSurroundColor, 1.0);
                return;
            }

            bool isLeftPanel = screen.x <= leftEnd;
            float panelWidth = max(0.1, leftEnd);
            vec2 localUv = isLeftPanel
                ? vec2(screen.x / panelWidth, screen.y)
                : vec2((screen.x - rightStart) / panelWidth, screen.y);

            vec2 eyeUv = fitEyeUv(localUv, uViewportAspect * panelWidth);
            if (eyeUv.x < 0.0 || eyeUv.x > 1.0 || eyeUv.y < 0.0 || eyeUv.y > 1.0) {
                gl_FragColor = vec4(uSurroundColor, 1.0);
                return;
            }

            int sampleIndex = isLeftPanel ? 0 : 1;
            if (uViewingMode == 1) {
                sampleIndex = isLeftPanel ? 1 : 0;
            }

            vec3 col = sampleDemoEye(sampleIndex, eyeUv);
            gl_FragColor = vec4(mix(uSurroundColor, col, windowMask(eyeUv)), 1.0);
        }
    """
}
