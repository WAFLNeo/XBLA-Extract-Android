package dev.xbla.extract.ui;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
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

    private static List<View> flatten(View root) {
        List<View> views = new ArrayList<>();
        collect(root, views);
        return views;
    }

    private static void collect(View view, List<View> out) {
        out.add(view);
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
        Activity activity = controller.get();

        View content = activity.findViewById(android.R.id.content);
        assertNotNull(content);
        ScrollView scroll = (ScrollView) ((ViewGroup) content).getChildAt(0);
        assertNotNull("root scroll view", scroll);

        List<View> views = flatten(scroll);
        List<String> labels = new ArrayList<>();
        for (View view : views) {
            if (view instanceof TextView) {
                CharSequence text = ((TextView) view).getText();
                if (text != null) {
                    labels.add(text.toString());
                }
            }
        }

        assertTrue("title", labels.contains("XBLA Extract"));
        assertTrue("file button", labels.contains("Choose file"));
        assertTrue("folder button", labels.contains("Choose folder"));
        assertTrue("extract button", labels.contains("Extract to folder"));

        Button extract = null;
        EditText folder = null;
        for (View view : views) {
            if (view instanceof Button
                    && "Extract to folder".equals(((Button) view).getText().toString())) {
                extract = (Button) view;
            }
            if (view instanceof EditText) {
                folder = (EditText) view;
            }
        }
        assertNotNull(extract);
        assertFalse("extract starts disabled", extract.isEnabled());
        assertNotNull("sub-folder name field", folder);
        assertEquals("", folder.getText().toString());
    }

    @Test
    public void activitySurvivesRecreate() {
        ActivityController<MainActivity> controller =
                Robolectric.buildActivity(MainActivity.class).setup();
        controller.pause().stop().destroy();
        controller = Robolectric.buildActivity(MainActivity.class).setup();
        assertNotNull(controller.get().findViewById(android.R.id.content));
    }
}
