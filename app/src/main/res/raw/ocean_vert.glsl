attribute vec3 position;
attribute vec3 normal;
attribute vec4 pigment;
attribute vec4 motion;
uniform mat4 view;
uniform vec2 scale;
uniform vec2 center;
uniform highp float time;
uniform int species;
varying mediump vec3 tint;
varying mediump vec3 n;
varying mediump vec3 pos;

mat2 turn(float angle) {
    float s = sin(angle);
    float c = cos(angle);
    return mat2(c, s, -s, c);
}

void main() {
    vec3 p = position;
    vec3 dir = normal;
    float beat = time * 2.5;
    if (species == 1) {
        // Waves travel along each pectoral fin. Keep the head stable.
        float wing = abs(p.x) * .7;
        float phase = beat - wing * 2.4 + p.z * 1.2;
        p.y += wing * wing * (.43 * sin(phase) - .17);
        dir.x -= sign(p.x) * dir.y * wing * (.6 * sin(phase) - .72 * wing * cos(phase) - .24);
        p.x += .13 * sin(beat + p.z * 3.) * smoothstep(.6, 1.9, -p.z);
    } else if (species == 2) {
        float tail = smoothstep(-.44, 1., p.x);
        p.z += .27 * tail * sin(beat * 2. - 3.1 * p.x);
        p.x -= .06 * tail;
        dir.x += dir.z * .62 * tail * cos(beat * 2. - 3.1 * p.x);
    } else if (species == 3) {
        // Each arm lifts, reaches and settles, with the disc planted.
        float radius = length(p.xz);
        float arm = smoothstep(.24, .99, radius);
        float phase = 2.05 * time + 2. * atan(p.z, p.x + .00001) - 2.8 * radius;
        float lift = (.5 + .5 * sin(phase)) * arm;
        mat2 sweep = turn(.15 * arm * cos(phase));
        p.xz = sweep * p.xz * (1. - .18 * lift * lift);
        p.y += .34 * lift * lift;
        dir.xz = sweep * dir.xz - .68 * lift * dir.y * p.xz;
    } else if (species == 4) {
        // Fixed base, current passing through the crown with softer secondary eddies.
        float h = max(0., p.y + .78);
        float flow = 1.85 * time - 1.32 * h + .55 * p.z;
        float flutter = sin(2.95 * time - 2.4 * h + 2.1 * p.x);
        vec2 bend = vec2(.156 * sin(flow) + .044 * flutter, .103 * cos(flow + p.x));
        p.xz += h * h * bend;
        p.y -= .62 * h * h * dot(bend,bend);
        dir.y -= 2. * h * dot(dir.xz, bend);
    } else if (species == 5) {
        // Rotate each spine as a rigid rod around its own socket.
        if (motion.w > .5) {
            vec3 root = motion.xyz;
            float phase = dot(root,vec3(5.,7.,-4.));
            mat2 tilt = turn(.34 * sin(time * 2.7 + phase));
            mat2 sweep = turn(.31 * cos(time * 2.25 + phase + root.z * 3.));
            p -= root;
            p.xy = tilt * p.xy;
            p.yz = sweep * p.yz;
            p += root;
            dir.xy = tilt * dir.xy;
            dir.yz = sweep * dir.yz;
        }
    } else if (species == 6) {
        float gait = time * 3.65;
        if (motion.w > .5) {
            // A contraction runs along the foot. Keep the sole against the sand.
            float wave = sin(gait + 6.5 * p.x);
            p.x += motion.x * .05 * wave;
            p.y += motion.x * .036 * wave * smoothstep(-.82, -.62, p.y);
            p.z *= 1. + motion.x * .068 * wave;
            float t = abs(motion.y);
            if (t > 0.) {
                float side = sign(motion.y);
                float probe = time * (2.4 + .25 * side) + side * 1.1 - 1.15 * t;
                vec3 base = vec3(-.818, -.303, side * .112);
                mat2 feel = turn(.41 * sin(probe) * (.48 + .52 * t));
                mat2 spread = turn(side * .3 * cos(1.75 * time + side - t));
                p -= base;
                p.xy = feel * p.xy;
                p.yz = spread * p.yz;
                p += base;
                dir.xy = feel * dir.xy;
                dir.yz = spread * dir.yz;
            }
            p += motion.z * vec3(.061 * sin(gait), .046 * cos(gait), .07 * sin(time * 1.6));
        } else {
            // The shell follows the foot with a slight lag.
            mat2 rock = turn(.055 * sin(gait - .85));
            p.xy = rock * (p.xy + vec2(0.,.47)) - vec2(0.,.47);
            dir.xy = rock * dir.xy;
        }
    }
    pos = (view * vec4(p, 1.)).xyz;
    n = mat3(view) * dir;
    tint = pigment.rgb;
    float perspective = 1. / (1. - .105 * pos.z);
    gl_Position = vec4(center + pos.xy * perspective * scale, -.36 * pos.z, 1.);
}
