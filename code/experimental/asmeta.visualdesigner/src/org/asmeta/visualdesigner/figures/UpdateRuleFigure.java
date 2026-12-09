package org.asmeta.visualdesigner.figures;

import org.eclipse.draw2d.ColorConstants;
import org.eclipse.draw2d.FigureUtilities;
import org.eclipse.draw2d.Graphics;
import org.eclipse.draw2d.geometry.Rectangle;
import org.eclipse.swt.graphics.Font;
import org.eclipse.swt.graphics.FontData;
import org.eclipse.swt.graphics.TextLayout;

public class UpdateRuleFigure extends RuleFigure {

    private static final int HORIZONTAL_PADDING = 8;
    private static final int VERTICAL_PADDING = 6;
    private static final int FONT_SIZE_REDUCTION = 2;

    private Font baseFont;
    private Font updateFont;

    public UpdateRuleFigure(String text) {
        super(text);
        label.setVisible(false);
    }

    @Override
    protected void paintFigure(Graphics graphics) {
        Rectangle bounds = getBounds().getCopy().shrink(1, 1);

        graphics.pushState();
        try {
            graphics.setBackgroundColor(ColorConstants.white);
            graphics.setForegroundColor(ColorConstants.black);
            graphics.fillRoundRectangle(bounds, 10, 10);
            graphics.drawRoundRectangle(bounds, 10, 10);

            Rectangle content = bounds.getCopy().shrink(HORIZONTAL_PADDING, VERTICAL_PADDING);
            String text = label.getText();

            if (content.width > 0 && content.height > 0 && text != null && !text.isBlank()) {
                graphics.setFont(getUpdateFont(graphics.getFont()));
                paintText(graphics, content, text);
            }
        } finally {
            graphics.popState();
        }
    }

    private void paintText(Graphics graphics, Rectangle content, String text) {
        Font font = graphics.getFont();
        TextLayout layout = new TextLayout(font.getDevice());

        try {
            layout.setFont(font);
            layout.setText(text);
            layout.setWidth(content.width);

            int[] offsets = layout.getLineOffsets();
            int lineHeight = graphics.getFontMetrics().getHeight();
            int visibleLines = Math.min(layout.getLineCount(), content.height / lineHeight);
            int top = content.y + (content.height - visibleLines * lineHeight) / 2;

            graphics.clipRect(content);

            for (int i = 0; i < visibleLines; i++) {
                String line = text.substring(offsets[i], offsets[i + 1]).strip();

                if (i == visibleLines - 1 && visibleLines < layout.getLineCount()) {
                    line = addEllipsis(line, content.width, font);
                }

                int width = FigureUtilities.getTextWidth(line, font);
                int left = content.x + Math.max(0, (content.width - width) / 2);
                graphics.drawText(line, left, top + i * lineHeight);
            }
        } finally {
            layout.dispose();
        }
    }

    private String addEllipsis(String text, int width, Font font) {
        String ellipsis = "...";
        String result = "";

        if (FigureUtilities.getTextWidth(ellipsis, font) <= width) {
            while (FigureUtilities.getTextWidth(text + ellipsis, font) > width) {
                int end = text.offsetByCodePoints(text.length(), -1);
                text = text.substring(0, end).stripTrailing();
            }

            result = text + ellipsis;
        }

        return result;
    }

    private Font getUpdateFont(Font font) {
        if (updateFont == null || baseFont != font) {
            disposeUpdateFont();

            FontData[] data = font.getFontData();
            for (FontData item : data) {
                item.setHeight(Math.max(1, item.getHeight() - FONT_SIZE_REDUCTION));
            }

            updateFont = new Font(font.getDevice(), data);
            baseFont = font;
        }

        return updateFont;
    }

    @Override
    public void removeNotify() {
        disposeUpdateFont();
        super.removeNotify();
    }

    private void disposeUpdateFont() {
        if (updateFont != null) {
            updateFont.dispose();
            updateFont = null;
            baseFont = null;
        }
    }
}