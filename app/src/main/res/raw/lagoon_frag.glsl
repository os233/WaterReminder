precision highp float;
varying vec2 uv;
uniform sampler2D lagoon;
uniform float time;
uniform float ripple;
uniform float aspect;
uniform vec3 shade;

void main() {
    vec2 p = uv;
    float x = p.x;
    float y = p.y;
    // Refraction is strongest at the surface, much slower over sand.
    float surface = 1. - smoothstep(.0,.27,y);
    float floorLight = smoothstep(.63, .94,y);
    float swell = sin(11. * x + time * 1.6 + sin(y * 15. - time));
    float wave = sin(28. * x - time * 1.9 + y * 32. + swell);
    p.y += (.018 * surface + .004 * floorLight) * (swell + .43 * wave);
    p.x += (.003 + .012 * surface + .006 * floorLight) * sin(y * 28. + time * 1.15 + swell);
    vec2 delta = (uv - vec2(.73,.44)) * vec2(aspect,1.);
    float d = length(delta);
    p += delta * .05 * sin(46. * d - 24. * ripple) * sin(ripple * 3.14159)
            * (1. - smoothstep(.0,.19,abs(d - ripple * .54)));
    vec3 col = texture2D(lagoon,p).rgb;
    float angle = (x - .88) / (.26 + y);
    float rays = pow(.5 + .5 * sin(angle * 12. + time + 1.5 * sin(angle * 7. - time * .65)),3.);
    col += vec3(.045,.074,.07) * rays * smoothstep(.2,.72,x) * (1. - y);
    col *= 1. + .1 * floorLight * wave;
    vec2 ground = (uv - shade.xy) * vec2(aspect * 3.1, 18.);
    col *= 1. - shade.z * exp(-dot(ground,ground));
    // Rising oxygen bubbles, with a bright lip and a small specular highlight.
    for (int i = 0; i < 9; i++) {
        float k = float(i);
        float h = fract(.317*k + time*((.04536+.00318*k)));
        vec2 c = vec2(.55 + .36 * fract(k*.739) + .019 * sin(8.*h + k), 1.03 - 1.08*h);
        vec2 b = (uv - c) * vec2(aspect,1.) / (.006 + .009 * fract(k*.423));
        float r = length(b);
        float rim = 1. - smoothstep(.0,.26,abs(r-.84));
        float light = 1. - smoothstep(.04,.34,length(b-vec2(.33,-.44)));
        col = mix(col,vec3(.89,1.,1.),(.31*rim + .66*light)*sin(3.14159*h));
    }
    gl_FragColor = vec4(col,1.);
}
