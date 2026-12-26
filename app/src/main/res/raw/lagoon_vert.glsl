attribute vec2 position;
varying mediump vec2 uv;
void main() {
    uv = vec2(.5 + .5 * position.x, .5 - .5 * position.y);
    gl_Position = vec4(position, .99, 1.);
}
