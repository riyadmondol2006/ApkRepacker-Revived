package com.riyadm.codeeditor.util;

import com.riyadm.codeeditor.lang.Language;

import java.util.Arrays;

/**
 * A text buffer that knows its rows, the lines as they show on the screen. A
 * row ends behind every line break and, with word wrap on, also where the next
 * word would not fit. Together the rows cover the text and its end marker.
 * <p>
 * An edit wraps only the lines it touches again and moves the rows behind them.
 */
public class Document extends TextBuffer {

	/** Measures chars for word wrap, in pixels */
	public interface TextFieldMetrics {
		int getAdvance(char c);

		int getRowWidth();
	}

	private TextFieldMetrics _metrics;
	private boolean _isWordWrap;
	/** Offsets of the first char of each row, of which there is at least one */
	private final IntList _rows = new IntList();

	/** metrics may be null as long as word wrap is off */
	public Document(TextFieldMetrics metrics) {
		_metrics = metrics;
		analyzeWordWrap();
	}

	/** Replaces the whole text, but keeps the undo steps */
	public synchronized void setText(CharSequence text) {
		String chars = text.toString();
		char[] buffer = new char[memoryNeeded(chars.length())];
		chars.getChars(0, chars.length(), buffer, 0);
		int lineCount = 1;
		for (int i = 0; i < chars.length(); ++i) {
			if (buffer[i] == Language.NEWLINE) {
				++lineCount;
			}
		}
		setBuffer(buffer, chars.length(), lineCount);
	}

	@Override
	public synchronized void setBuffer(char[] newBuffer, int textSize, int lineCount) {
		super.setBuffer(newBuffer, textSize, lineCount);
		analyzeWordWrap();
	}

	/** Takes effect with the next analyzeWordWrap(), which the caller has to call */
	public synchronized void setMetrics(TextFieldMetrics metrics) {
		_metrics = metrics;
	}

	public synchronized boolean isWordWrap() {
		return _isWordWrap;
	}

	public synchronized void setWordWrap(boolean enable) {
		if (enable != _isWordWrap) {
			_isWordWrap = enable;
			analyzeWordWrap();
		}
	}

	/** Computes all rows anew, for when the width or the look of the chars changed */
	public synchronized void analyzeWordWrap() {
		_rows.clear();
		appendRows(0, getTextLength(), _rows);
	}

	public synchronized int getRowCount() {
		return _rows.size;
	}

	/** Offset of the first char of the row, or -1 if there is no such row */
	public synchronized int getRowOffset(int row) {
		return isValidRow(row) ? _rows.values[row] : -1;
	}

	/** Number of chars with the line break or end marker, or 0 if there is no such row */
	public synchronized int getRowSize(int row) {
		return isValidRow(row) ? rowEnd(row) - _rows.values[row] : 0;
	}

	/** The chars counted by getRowSize() */
	public synchronized String getRow(int row) {
		return isValidRow(row) ? subSequence(_rows.values[row], getRowSize(row)).toString() : "";
	}

	/** The row that holds the char at charOffset, or -1 if there is no such char */
	public synchronized int findRowNumber(int charOffset) {
		return isValid(charOffset) ? rowAt(charOffset) : -1;
	}

	@Override
	public synchronized void insert(char[] c, int charOffset, long timestamp, boolean undoable) {
		Edit edit = new Edit(charOffset, 0);
		super.insert(c, charOffset, timestamp, undoable);
		edit.updateRows(c.length);
	}

	@Override
	public synchronized void delete(int charOffset, int totalChars, long timestamp, boolean undoable) {
		Edit edit = new Edit(charOffset, totalChars);
		super.delete(charOffset, totalChars, timestamp, undoable);
		edit.updateRows(0);
	}

	/** How UndoStack inserts chars from the gap again, or drops those before it */
	@Override
	synchronized void shiftGapStart(int displacement) {
		int inserted = Math.max(displacement, 0);
		int deleted = Math.max(-displacement, 0);
		Edit edit = new Edit(_gapStartIndex - deleted, deleted);
		super.shiftGapStart(displacement);
		edit.updateRows(inserted);
	}

	private boolean isValidRow(int row) {
		return row >= 0 && row < _rows.size;
	}

	private int rowAt(int charOffset) {
		int index = Arrays.binarySearch(_rows.values, 0, _rows.size, charOffset);
		// between two starts, the search gives -(index of the second) - 1
		return index >= 0 ? index : -index - 2;
	}

	/** Offset behind the last char of the row */
	private int rowEnd(int row) {
		return row + 1 < _rows.size ? _rows.values[row + 1] : getTextLength();
	}

	/** Like charAt(), without taking the lock for every char */
	private char at(int charOffset) {
		return _contents[logicalToRealIndex(charOffset)];
	}

	private boolean isLineStart(int charOffset) {
		return charOffset == 0 || at(charOffset - 1) == Language.NEWLINE;
	}

	/** Appends the offsets of the rows in [from, to), which has to consist of whole lines */
	private void appendRows(int from, int to, IntList rows) {
		if (from == to) {
			return;
		}
		rows.add(from);
		int rowWidth = _isWordWrap ? usableRowWidth() : 0;
		if (rowWidth > 0) {
			wrap(from, to, rowWidth, rows);
			return;
		}
		for (int i = from; i < to - 1; ++i) {
			if (at(i) == Language.NEWLINE) {
				rows.add(i + 1);
			}
		}
	}

	/**
	 * The width to wrap at, or 0 if lines can't be wrapped: the view has no
	 * width before its first layout, and hardly any in a tiny window.
	 */
	private int usableRowWidth() {
		if (_metrics == null) {
			return 0;
		}
		int width = _metrics.getRowWidth();
		return width > 0 && width >= 2 * _metrics.getAdvance('M') ? width : 0;
	}

	/**
	 * Appends the offsets of all rows in [from, to) except the first. A row
	 * takes as many words as fit, each with the whitespace char behind it. A
	 * word wider than a row starts on a new one and is split between chars.
	 */
	private void wrap(int from, int to, int rowWidth, IntList rows) {
		Ruler ruler = new Ruler(_metrics);
		int x = 0; // width of the complete words on the row
		int wordStart = from;
		int wordWidth = 0; // of a split word, only the part on its last row
		int i = from;
		while (i < to) {
			char c = at(i);
			int next = i + 1;
			int advance = ruler.getAdvance(c);
			if (Character.isHighSurrogate(c) && next < to && Character.isLowSurrogate(at(next))) {
				advance += ruler.getAdvance(at(next));
				++next;
			}

			if (wordWidth + advance > rowWidth) {
				// what there is of the word fills a row of its own
				if (x > 0) {
					rows.add(wordStart);
				}
				if (i > wordStart) {
					rows.add(i);
				}
				x = 0;
				wordWidth = 0;
			}
			wordWidth += advance;

			if (isWordEnd(c)) {
				if (x > 0 && x + wordWidth > rowWidth) {
					rows.add(wordStart);
					x = 0;
				}
				x += wordWidth;
				wordStart = next;
				wordWidth = 0;
				if (c == Language.NEWLINE) {
					x = 0;
					if (next < to) {
						rows.add(next);
					}
				}
			}
			i = next;
		}
	}

	private static boolean isWordEnd(char c) {
		return c == ' ' || c == Language.TAB || c == Language.NEWLINE || c == Language.EOF;
	}

	/**
	 * Updates the rows for one edit. It is created before the edit is made, to
	 * find the lines it touches while the rows still match the text.
	 */
	private final class Edit {
		private final int _offset;
		private final int _deleted;
		/** First row of the line the edit starts in */
		private final int _firstRow;
		/** The row right behind the deleted chars if a line starts there, or -1 */
		private final int _tailRow;
		/** First row of the first line that starts after the deleted chars */
		private final int _nextLineRow;

		Edit(int offset, int deleted) {
			_offset = offset;
			_deleted = deleted;

			int first = rowAt(offset);
			while (!isLineStart(_rows.values[first])) {
				--first;
			}
			_firstRow = first;

			int tail = offset + deleted;
			int row = rowAt(tail);
			_tailRow = isLineStart(tail) ? row : -1;
			do {
				++row;
			}
			while (row < _rows.size && !isLineStart(_rows.values[row]));
			_nextLineRow = row;
		}

		/** To be called when the edit is done and has put inserted chars at its offset */
		void updateRows(int inserted) {
			int shift = inserted - _deleted;
			// if the text behind the edit still starts a line, it has not changed
			boolean isTailKept = _tailRow >= 0 && isLineStart(_offset + inserted);
			int keptRow = isTailKept ? _tailRow : _nextLineRow;
			int from = _rows.values[_firstRow];
			int to = keptRow < _rows.size ? _rows.values[keptRow] + shift : getTextLength();

			IntList changed = new IntList();
			appendRows(from, to, changed);
			_rows.replace(_firstRow, keptRow, changed);
			for (int i = _firstRow + changed.size; i < _rows.size; ++i) {
				_rows.values[i] += shift;
			}
		}
	}

	/** Remembers the widths of the ASCII chars while wrapping, since measuring text is slow */
	private static final class Ruler {
		private final TextFieldMetrics _metrics;
		private final int[] _widths = new int[128];

		Ruler(TextFieldMetrics metrics) {
			_metrics = metrics;
			Arrays.fill(_widths, -1);
		}

		int getAdvance(char c) {
			if (c >= _widths.length) {
				return _metrics.getAdvance(c);
			}
			if (_widths[c] < 0) {
				_widths[c] = _metrics.getAdvance(c);
			}
			return _widths[c];
		}
	}

	/** A growing int array; a large file has too many rows for boxed ones */
	private static final class IntList {
		int[] values = new int[16];
		int size;

		void clear() {
			size = 0;
		}

		void add(int value) {
			ensureCapacity(size + 1);
			values[size++] = value;
		}

		/** Puts all values of other in the place of those in [from, to) */
		void replace(int from, int to, IntList other) {
			int newSize = size - (to - from) + other.size;
			ensureCapacity(newSize);
			System.arraycopy(values, to, values, from + other.size, size - to);
			System.arraycopy(other.values, 0, values, from, other.size);
			size = newSize;
		}

		private void ensureCapacity(int capacity) {
			if (capacity > values.length) {
				values = Arrays.copyOf(values, Math.max(capacity, values.length * 2));
			}
		}
	}
}
