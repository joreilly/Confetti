package dev.johnoreilly.confetti.livery

import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The link preview pictures; `:livery:link-images`' tests check which one a conference gets. */
class SessionLinkDesignsTest {
    @Test fun nothingRunsPastTheBottomEdge() {
        // Every input at its limit: the speakers' photos, the last thing drawn, are whole.
        val c = SessionLinkContract
        val designs = AllDesigns.filter { it.contract == c }
        assertTrue(designs.isNotEmpty())
        designs.forEach { design ->
            val image = ImageIO.read(render(capture(design, design.templates.single()), c.data(c.examples.getValue("long"))).inputStream())
            assertEquals(1200 to 630, image.width to image.height)
            // The placeholder photo is two colours, its second the shoulders at the bottom.
            val rows = (0 until image.height).filter { y -> (0 until image.width / 3).any { x -> image.getRGB(x, y) == PreviewImages.BACKGROUND.toInt() } }
            assertTrue(rows.isNotEmpty() && rows.last() < image.height - 30, "${design.id}: photos end at ${rows.lastOrNull()}")
        }
    }
}
