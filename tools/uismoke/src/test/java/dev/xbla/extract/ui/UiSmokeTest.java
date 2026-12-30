package dev.xbla.extract.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

/** Builds the real activity on the JVM to catch layout/theme crashes an emulator would show. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
public class UiSmokeTest {

    private static List<String> textOf(View root) {
        List<String> labels = new ArrayList<>();
        collect(root, labels);
        return labels;
    }

    private static void collect(View view, List<String> out) {
        if (view instanceof TextView) {
            CharSequence text = ((TextView) view).getText();
            if (text != null) {
                out.add(text.toString());
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collect(group.getChildAt(i), out);
            }
        }
    }

    @Test
    public void activityBuildsItsLayout() {
        ActivityController<MainActivity> controller =
                Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity activity = controller.get();

        View content = activity.findViewById(android.R.id.content);
        assertNotNull(content);
        assertNotNull("root scroll view", (ScrollView) ((ViewGroup) content).getChildAt(0));

        List<String> labels = textOf(content);
        assertTrue("title", labels.contains(UiText.APP_TITLE));
        assertTrue("subtitle", labels.contains(UiText.APP_SUBTITLE));
        assertTrue("step 1", labels.contains(UiText.STEP_SOURCE));
        assertTrue("step 2", labels.contains(UiText.STEP_FOLDER));
        assertTrue("choose file", labels.contains(UiText.BUTTON_CHOOSE_FILE));
        assertTrue("choose folder", labels.contains(UiText.BUTTON_CHOOSE_FOLDER));
        assertTrue("extract", labels.contains(UiText.BUTTON_EXTRACT));
        assertTrue("footer", labels.contains(UiText.FOOTER_NOTE));

        assertEquals(UiText.BUTTON_EXTRACT, activity.extractButton.getText().toString());
        assertEquals(UiText.STATUS_NO_SOURCE, activity.sourceStatus.getText().toString());
        assertEquals(UiText.STATUS_NO_FOLDER, activity.folderStatus.getText().toString());
        assertEquals(UiText.OPTION_SKIP_JUNK, activity.skipJunk.getText().toString());
        assertTrue("skip junk on by default", activity.skipJunk.isChecked());
        assertFalse("extract starts disabled", activity.extractButton.isEnabled());
        assertEquals("", activity.folderName.getText().toString());
    }

    @Test
    public void activitySurvivesRecreate() {
        ActivityController<MainActivity> controller =
                Robolectric.buildActivity(MainActivity.class).setup();
        controller.pause().stop().destroy();
        controller = Robolectric.buildActivity(MainActivity.class).setup();
        Activity activity = controller.get();
        assertNotNull(activity.findViewById(android.R.id.content));
    }
}
