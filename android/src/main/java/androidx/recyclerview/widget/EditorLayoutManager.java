package androidx.recyclerview.widget;

import android.content.Context;
import android.view.View;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.klaver.notes.presentation.view.misc.ListScrollMetrics;
import java.util.HashMap;
import java.util.function.IntPredicate;

/**
 * Layout manager of the list editor ({@code EditorListView}): a {@link LinearLayoutManager} that
 * never lays out the rows of the items folded away ({@link #setHidden}: subtasks of a folded task,
 * folded checked subtasks, subtasks folded during a drag). Laid out with no height, they would all
 * be created, bound and laid out to fill the screen (a task with a hundred subtasks folded, or all
 * the subtasks while a task is dragged): they are skipped as the list fills the screen, their rows
 * are only created once shown again.
 *
 * <p>{@link #layoutChunk} is package-private, with a parameter of a package-private type: hence
 * this class in Java, in the RecyclerView package. Before an animation, the list lays out its rows
 * as they were ("pre-layout", in the positions of then): the items hidden then are those skipped
 * by the last layout ({@link #hiddenBefore}), so that rows unfolded appear, and rows folded
 * disappear, with an animation of the rows around them.
 *
 * <p>The height of the note and how far the list is scrolled in it come from {@link
 * ListScrollMetrics}: the heights of the rows seen, not the average of those on screen.
 */
public class EditorLayoutManager extends LinearLayoutManager {

    /** Whether the item at a position of the adapter of the list is folded away. */
    @NonNull private IntPredicate hidden = position -> false;

    /**
     * A row kept laid out wherever it is, with all the rows between it and the screen: the item
     * dragged, while the list scrolls far from its place (the touch helper ends a drag whose row is
     * recycled). Null otherwise.
     */
    @Nullable private View keptView;

    /** Whether the items were hidden, by position, as the last layout found them. */
    private final HashMap<Integer, Boolean> hiddenBefore = new HashMap<>();

    /** The height of the note and how far the list is scrolled in it, see {@link #setRows}. */
    @NonNull
    private final ListScrollMetrics scrollMetrics =
            new ListScrollMetrics(position -> hidden.test(position));

    public EditorLayoutManager(@NonNull Context context) {
        super(context);
    }

    public void setHidden(@NonNull IntPredicate hidden) {
        this.hidden = hidden;
        scrollMetrics.invalidateRows();
    }

    /** Identity of the rows, by which they keep their height: see {@link ListScrollMetrics}. */
    public void setRows(@NonNull ListScrollMetrics.Rows rows) {
        scrollMetrics.setRows(rows);
    }

    /**
     * The height of the note and how far the list is scrolled in it, also read by its fast
     * scroller ({@code ListScrollHelper}).
     */
    @NonNull
    public ListScrollMetrics getScrollMetrics() {
        return scrollMetrics;
    }

    @Override
    public int computeVerticalScrollOffset(@NonNull RecyclerView.State state) {
        if (mRecyclerView == null || state.isPreLayout()) return 0;
        return scrollMetrics.offset(mRecyclerView);
    }

    @Override
    public int computeVerticalScrollRange(@NonNull RecyclerView.State state) {
        if (mRecyclerView == null || state.isPreLayout()) return 0;
        return scrollMetrics.range(mRecyclerView);
    }

    @Override
    public int computeVerticalScrollExtent(@NonNull RecyclerView.State state) {
        return getHeight();
    }

    @Override
    public int scrollVerticallyBy(
            int dy, RecyclerView.Recycler recycler, RecyclerView.State state) {
        int consumed = super.scrollVerticallyBy(dy, recycler, state);
        scrollMetrics.invalidateMeasures();
        return consumed;
    }

    @Override
    public void onLayoutCompleted(RecyclerView.State state) {
        super.onLayoutCompleted(state);
        scrollMetrics.invalidateRows();
    }

    @Override
    public void onItemsChanged(@NonNull RecyclerView recyclerView) {
        scrollMetrics.invalidateRows();
    }

    @Override
    public void onItemsAdded(@NonNull RecyclerView recyclerView, int positionStart, int itemCount) {
        scrollMetrics.invalidateRows();
    }

    @Override
    public void onItemsRemoved(
            @NonNull RecyclerView recyclerView, int positionStart, int itemCount) {
        scrollMetrics.invalidateRows();
    }

    @Override
    public void onItemsUpdated(
            @NonNull RecyclerView recyclerView, int positionStart, int itemCount) {
        scrollMetrics.invalidateRows();
    }

    @Override
    public void onItemsMoved(@NonNull RecyclerView recyclerView, int from, int to, int itemCount) {
        scrollMetrics.invalidateRows();
    }

    @Nullable
    public View getKeptView() {
        return keptView;
    }

    public void setKeptView(@Nullable View keptView) {
        this.keptView = keptView;
    }

    @Override
    public void onLayoutChildren(
            @NonNull RecyclerView.Recycler recycler, @NonNull RecyclerView.State state) {
        // The pre-layout of an animation reads what the last layout found, the layout sets it again
        if (!state.isPreLayout()) hiddenBefore.clear();
        super.onLayoutChildren(recycler, state);
    }

    @Override
    void layoutChunk(
            RecyclerView.Recycler recycler,
            RecyclerView.State state,
            LayoutState layoutState,
            LayoutChunkResult result) {
        // Not the rows of the scrap list, laid out for the animations of the rows that disappear
        if (layoutState.mScrapList == null) {
            while (layoutState.hasMore(state)
                    && skips(layoutState.mCurrentPosition, recycler, state)) {
                layoutState.mCurrentPosition += layoutState.mItemDirection;
            }
            if (!layoutState.hasMore(state)) {
                result.mFinished = true;
                return;
            }
        }
        super.layoutChunk(recycler, state, layoutState, result);
    }

    /** Whether the row at {@code position} (of this layout) is left out. */
    private boolean skips(
            int position, RecyclerView.Recycler recycler, RecyclerView.State state) {
        if (!state.isPreLayout()) {
            boolean isHidden = hidden.test(position);
            hiddenBefore.put(position, isHidden);
            return isHidden;
        }
        Boolean before = hiddenBefore.get(position);
        if (before != null) return before;
        // Not met by the last layout: laid out then if it has a row, else as it is now
        for (RecyclerView.ViewHolder scrap : recycler.getScrapList()) {
            if (scrap.getLayoutPosition() == position) return false;
        }
        if (mRecyclerView == null) return false;
        int now = mRecyclerView.mAdapterHelper.findPositionOffset(position);
        return now != RecyclerView.NO_POSITION && hidden.test(now);
    }

    /** No row prepared ahead for an item folded away: it would never be shown. */
    @Override
    public void collectAdjacentPrefetchPositions(
            int dx,
            int dy,
            @NonNull RecyclerView.State state,
            @NonNull LayoutPrefetchRegistry layoutPrefetchRegistry) {
        super.collectAdjacentPrefetchPositions(
                dx,
                dy,
                state,
                (position, distance) -> {
                    if (!hidden.test(position)) {
                        layoutPrefetchRegistry.addPosition(position, distance);
                    }
                });
    }

    @Override
    protected void calculateExtraLayoutSpace(
            @NonNull RecyclerView.State state, @NonNull int[] extraLayoutSpace) {
        super.calculateExtraLayoutSpace(state, extraLayoutSpace);
        View kept = keptView;
        if (kept == null || kept.getParent() != mRecyclerView) return;
        int top = getDecoratedTop(kept);
        int bottom = getDecoratedBottom(kept);
        // The space up to it, and its height as a margin
        if (top < 0) {
            extraLayoutSpace[0] = Math.max(extraLayoutSpace[0], bottom - 2 * top);
        }
        if (bottom > getHeight()) {
            extraLayoutSpace[1] = Math.max(extraLayoutSpace[1], 2 * bottom - top - getHeight());
        }
    }
}
