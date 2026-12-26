precision mediump float;
varying vec3 tint;
varying vec3 n;
varying vec3 pos;
uniform highp float time;
void main() {
    vec3 N = normalize(n);
    if (N.z < 0.) N = -N;
    vec3 sun = normalize(vec3(.53, .84, .52));
    float diffuse = max(dot(N,sun),0.);
    float sky = .5 + .5 * N.y;
    float edge = pow(1. - min(1.,N.z),3.);
    float spec = pow(max(dot(N,normalize(sun + vec3(0.,0.,1.))),0.),35.);
    float surf = sin(13. * pos.y + 4. * pos.x + 1.4 * sin(pos.x * 8. + time) + time);
    vec3 caustic = vec3(.17,.24,.23) * diffuse * pow(.5 + .5 * surf, 10.);
    vec3 col = tint * (vec3(.47,.59,.7) + .19 * sky + vec3(.58,.48,.32) * diffuse + caustic);
    col += vec3(.54,.92,1.) * (.29 * edge + .18 * spec + .11 * pow(sky,6.));
    col += vec3(.04,.09,.14) * max(0.,-pos.z);
    gl_FragColor = vec4(col,1.);
}
