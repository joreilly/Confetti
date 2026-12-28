package dev.johnoreilly.confetti.livery

import de.infix.testBalloon.framework.core.testSuite
import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The link preview pictures; `:livery:link-images`' tests check which one a conference gets. */
val SessionLinkDesignsTest by testSuite {
    /** The pixels of the speakers' row: 52 dp of photos over 24 dp of padding, at two pixels a dp. */
    fun BufferedImage.speakers(): IntArray = getRGB(0, height - 152, width, 152, null, 0, width)

    /**
     * The speakers' row sits at the bottom, so while everything fits, a longer title leaves it as it
     * was. Too tall a title pushes it down, where the picture's padding cuts it.
     */
    test("aLongTitleLeavesTheSpeakersWhole") {
        val c = SessionLinkContract
        val designs = AllDesigns.filter { it.contract == c }
        assertTrue(designs.isNotEmpty())
        val long = c.examples.getValue("long")
        val moved = designs.filter { design ->
            val captured = capture(design, design.templates.single())
            fun draw(values: Map<out Field, Any>) = ImageIO.read(render(captured, c.data(values)).inputStream())
            val full = draw(long)
            assertEquals(1200 to 630, full.width to full.height)
            !full.speakers().contentEquals(draw(long + (c.title to "Short")).speakers())
        }
        assertEquals(emptyList(), moved.map { it.id }, "designs whose speakers a long title pushes down")
    }
}
