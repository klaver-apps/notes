package androidx.recyclerview.widget

import android.graphics.drawable.Drawable
import android.graphics.drawable.StateListDrawable
import androidx.recyclerview.R

/**
 * Attaches the RecyclerView fast scroller with drawables created in code.
 *
 * RecyclerView only offers it through XML attributes (`app:fastScrollEnabled`), which inflate the
 * drawables itself: an animated thumb could not be given a view to redraw. The constructor is
 * package-private, hence this file in the RecyclerView package.
 */
fun RecyclerView.attachFastScroller(
    verticalThumb: StateListDrawable,
    verticalTrack: Drawable,
    horizontalThumb: StateListDrawable,
    horizontalTrack: Drawable,
) {
    FastScroller(
        this,
        verticalThumb,
        verticalTrack,
        horizontalThumb,
        horizontalTrack,
        resources.getDimensionPixelSize(R.dimen.fastscroll_default_thickness),
        resources.getDimensionPixelSize(R.dimen.fastscroll_minimum_range),
        resources.getDimensionPixelOffset(R.dimen.fastscroll_margin),
    )
}
