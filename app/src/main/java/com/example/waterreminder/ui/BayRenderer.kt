package com.example.waterreminder.ui

import android.content.res.Resources
import android.graphics.BitmapFactory
import android.opengl.GLES20.*
import android.opengl.GLUtils
import android.opengl.Matrix
import com.example.waterreminder.R
import com.example.waterreminder.data.Visitor
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

private data class Pose(
    val mesh: Int, val species: Int, val yaw: Float, val pitch: Float, val roll: Float, val scale: Float
)

private fun pose(visitor: Visitor) = when (visitor) {
    Visitor.RAY -> Pose(R.raw.marine_ray, 1, -35f, 31f, -18f, .62f)
    Visitor.FISH -> Pose(R.raw.marine_fish, 2, 16f, 10f, -5f, .87f)
    Visitor.STAR -> Pose(R.raw.marine_star, 3, -15f, 54f, 8f, .92f)
    Visitor.CORAL -> Pose(R.raw.marine_coral, 4, -21f, 12f, 3f, .81f)
    Visitor.URCHIN -> Pose(R.raw.marine_urchin, 5, 0f, 10f, 0f, .88f)
    Visitor.SHELL -> Pose(R.raw.marine_shell, 6, 0f, 12f, 0f, .84f)
}

private fun Resources.program(vertex: Int, fragment: Int): Int {
    val program = glCreateProgram()
    val status = IntArray(1)
    fun attach(type: Int, source: Int) {
        val shader = glCreateShader(type)
        glShaderSource(shader, openRawResource(source).bufferedReader().use { it.readText() })
        glCompileShader(shader)
        glGetShaderiv(shader, GL_COMPILE_STATUS, status, 0)
        check(status[0] != 0) { glGetShaderInfoLog(shader) }
        glAttachShader(program, shader)
        glDeleteShader(shader)
    }
    attach(GL_VERTEX_SHADER, vertex)
    attach(GL_FRAGMENT_SHADER, fragment)
    glBindAttribLocation(program, 0, "position")
    glBindAttribLocation(program, 1, "normal")
    glBindAttribLocation(program, 2, "pigment")
    glBindAttribLocation(program, 3, "motion")
    glLinkProgram(program)
    glGetProgramiv(program, GL_LINK_STATUS, status, 0)
    check(status[0] != 0) { glGetProgramInfoLog(program) }
    return program
}

/** 一个 EGL 上下文只持有一张海底纹理和当前伙伴的顶点、索引缓冲。 */
internal class BayRenderer(private val resources: Resources) {
    private val water = resources.program(R.raw.lagoon_vert, R.raw.lagoon_frag)
    private val model = resources.program(R.raw.ocean_vert, R.raw.ocean_frag)
    private val waterTime = glGetUniformLocation(water, "time")
    private val aspect = glGetUniformLocation(water, "aspect")
    private val shade = glGetUniformLocation(water, "shade")
    private val ripple = glGetUniformLocation(water, "ripple")
    private val clock = glGetUniformLocation(model, "time")
    private val center = glGetUniformLocation(model, "center")
    private val scale = glGetUniformLocation(model, "scale")
    private val view = glGetUniformLocation(model, "view")
    private val species = glGetUniformLocation(model, "species")
    private val rotation = FloatArray(16)
    private val buffers = IntArray(2)
    private var current: Visitor? = null
    private var indexCount = 0
    private var stride = 0
    private val quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
        rewind()
    }

    init {
        val texture = IntArray(1)
        glGenTextures(1, texture, 0)
        glBindTexture(GL_TEXTURE_2D, texture[0])
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE)
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE)
        val bitmap = BitmapFactory.decodeResource(resources, R.drawable.lagoon)
        GLUtils.texImage2D(GL_TEXTURE_2D, 0, bitmap, 0)
        bitmap.recycle()
        glGenBuffers(2, buffers, 0)
        glEnableVertexAttribArray(0)
    }

    // 随包 GLB 的前 28 字节为位置、法线和颜色。海胆和塔螺另有 4 字节的 _MOTION。
    private fun upload(mesh: Int) {
        val bytes = resources.openRawResource(mesh).use { it.readBytes() }
        val header = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val jsonLength = header.getInt(12)
        val json = JSONObject(String(bytes, 20, jsonLength, Charsets.UTF_8))
        val views = json.getJSONArray("bufferViews")
        stride = views.getJSONObject(0).getInt("byteStride")
        val binary = 28 + jsonLength
        fun copy(target: Int, i: Int) {
            val part = views.getJSONObject(i)
            val size = part.getInt("byteLength")
            val data = ByteBuffer.allocateDirect(size)
            data.put(bytes, binary + part.optInt("byteOffset"), size).rewind()
            glBufferData(target, size, data, GL_STATIC_DRAW)
        }
        copy(GL_ARRAY_BUFFER, 0)
        copy(GL_ELEMENT_ARRAY_BUFFER, 1)
        indexCount = views.getJSONObject(1).getInt("byteLength") / 2
    }

    fun draw(scene: BayFrame, time: Float, pulse: Float) {
        val ratio = scene.width.toFloat() / scene.height
        glViewport(0, 0, scene.width, scene.height)
        glClear(GL_DEPTH_BUFFER_BIT)
        glDisable(GL_DEPTH_TEST)
        glUseProgram(water)
        glBindBuffer(GL_ARRAY_BUFFER, 0)
        glVertexAttribPointer(0, 2, GL_FLOAT, false, 0, quad)
        glUniform1f(aspect, ratio)
        glUniform1f(waterTime, time)
        glUniform1f(ripple, pulse)
        val visitor = scene.visitor
        val swimming = visitor == Visitor.FISH || visitor == Visitor.RAY
        val beat = sin(time * 1.25f)
        val arc = sin(pulse * Math.PI).toFloat()
        val drift = if (swimming) sin(time * .65f) else 0f
        val pose = visitor?.let(::pose)
        // 给转弯和探出的触角留出水平空间，尤其是窄屏首页。
        val size = (pose?.scale ?: 0f) * when {
            visitor == Visitor.SHELL && scene.gallery -> min(.88f, ratio * .66f)
            visitor == Visitor.SHELL -> min(.74f, ratio * .35f)
            scene.gallery -> min(if (swimming) 1.04f else .91f, ratio * .88f)
            else -> min(.79f, ratio * .46f)
        }

        // 在沙面上走椭圆，朝向取路径切线，转弯时头部先换向。
        val phase = time * .355f + .08f
        val camera = scene.turn * (Math.PI.toFloat() / 180f)
        val travel = when (visitor) {
            Visitor.SHELL -> -(sin(phase) * cos(camera) + .42f * cos(phase) * sin(camera)) *
                if (scene.gallery) .205f else .096f
            Visitor.STAR -> sin(time * .65f) * if (scene.gallery) .058f else .027f
            Visitor.URCHIN -> sin(time * .85f) * if (scene.gallery) .047f else .022f
            else -> 0f
        }
        val x = when {
            scene.gallery -> drift * .12f + travel
            swimming -> .434f + drift * .052f - .065f * arc
            else -> .49f + travel
        }
        val y = when {
            swimming -> .08f + .07f * beat + arc * .085f
            visitor == Visitor.SHELL -> (if (scene.gallery) -.11f else -.042f) +
                .09f * (.42f * cos(phase) * cos(camera) - sin(phase) * sin(camera))
            scene.gallery -> -.08f
            else -> -.04f
        }
        // 用同一中心和模型尺度计算投影，避免爬行时阴影留在原地。
        val ground = when (visitor) {
            Visitor.SHELL -> .88f
            Visitor.CORAL -> .90f
            Visitor.URCHIN -> .85f
            else -> .81f
        }
        glUniform3f(shade, .5f * (1f + x), .5f * (1f - y + ground * size),
            if (visitor != null && !swimming) .42f else 0f)
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4)

        if (pose == null) return
        glEnable(GL_DEPTH_TEST)
        glUseProgram(model)
        glBindBuffer(GL_ARRAY_BUFFER, buffers[0])
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, buffers[1])
        if (current != visitor) {
            upload(pose.mesh)
            current = visitor
        }
        glEnableVertexAttribArray(1)
        glEnableVertexAttribArray(2)
        glVertexAttribPointer(0, 3, GL_FLOAT, false, stride, 0)
        glVertexAttribPointer(1, 3, GL_FLOAT, false, stride, 12)
        glVertexAttribPointer(2, 4, GL_UNSIGNED_BYTE, true, stride, 24)

        if (stride == 32) {
            glEnableVertexAttribArray(3)
            glVertexAttribPointer(3, 4, GL_BYTE, true, stride, 28)
        }
        val heading = when (visitor) {
            Visitor.SHELL -> atan2(.42f * sin(phase), cos(phase)) * (180f / Math.PI.toFloat())
            Visitor.STAR -> 6f * sin(time * 1.025f)
            Visitor.URCHIN -> 5f * sin(time * .85f)
            Visitor.CORAL -> 0f
            else -> beat * 11f
        }
        Matrix.setIdentityM(rotation, 0)
        Matrix.rotateM(rotation, 0, pose.roll + drift * 6f, 0f, 0f, 1f)
        Matrix.rotateM(rotation, 0, pose.pitch + drift * 7f, 1f, 0f, 0f)
        Matrix.rotateM(rotation, 0, pose.yaw + scene.turn + heading, 0f, 1f, 0f)
        glUniformMatrix4fv(view, 1, false, rotation, 0)
        glUniform1f(clock, time + arc * .18f)
        glUniform1i(species, pose.species)
        glUniform2f(center, x, y)
        glUniform2f(scale, size / ratio, size)
        glDrawElements(GL_TRIANGLES, indexCount, GL_UNSIGNED_SHORT, 0)
        glDisableVertexAttribArray(1)
        glDisableVertexAttribArray(2)
        glDisableVertexAttribArray(3)
    }
}
