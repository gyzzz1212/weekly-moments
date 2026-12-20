package cn.weeklymoments.guard;

/** No text matching: a chat message saying "朋友圈" cannot trigger a block. */
public final class PageMatcher {
    public static final String WECHAT = "com.tencent.mm";
    private static final String SNS = "com.tencent.mm.plugin.sns.ui.";

    public static boolean isWechatPage(String name) {
        if (isMoments(name)) return true;
        return isActivity(name) && (name.startsWith(WECHAT + ".") || name.startsWith("."));
    }

    static boolean isActivity(String name) {
        return name != null && !name.contains("$") && (name.endsWith("UI") || name.endsWith("Activity"));
    }

    public static boolean isPersonal(String name) {
        return isMoments(name) && isPersonalClass(simpleName(name));
    }

    public static boolean isMoments(String name) {
        if (name == null || name.contains("$")) return false;
        if (name.startsWith(SNS) || name.startsWith(".plugin.sns.ui.")) {
            return isActivity(name) || isPersonalClass(simpleName(name)) || isTimeline(name);
        }
        return name.indexOf('.') < 0 && (isPersonalClass(name) || isTimeline(name));
    }

    private static boolean isPersonalClass(String name) {
        return name.startsWith("SnsUserUI");
    }

    public static boolean shouldBlock(String pkg, String page, boolean all, boolean personalOrigin) {
        if (!WECHAT.equals(pkg) || !isMoments(page)) return false;
        return all || isPersonal(page) || (personalOrigin && !isTimeline(page));
    }

    private static boolean isTimeline(String name) {
        return simpleName(name).startsWith("SnsTimeLineUI");
    }

    private static String simpleName(String name) {
        return name.substring(name.lastIndexOf('.') + 1);
    }

    static final class WechatPage {
        private String page = "";
        private int window = -1;
        private boolean personalOrigin;

        boolean matches(String name, int windowId) {
            return page.equals(name) && window == windowId;
        }

        boolean update(String name, int windowId) {
            boolean changed = !matches(name,windowId);
            page = name;
            window = windowId;
            if (isPersonal(name)) personalOrigin = true;
            else if (!isMoments(name) || isTimeline(name)) personalOrigin = false;
            return changed;
        }

        boolean differentWindow(int windowId) {
            return window >= 0 && windowId >= 0 && windowId != window;
        }

        void paneDisappeared(String name, int windowId) {
            if (matches(name,windowId)) clear();
        }

        boolean shouldBlock(String pkg, boolean all) {
            return PageMatcher.shouldBlock(pkg, page, all, personalOrigin);
        }

        void clear() {
            page = "";
            window = -1;
            personalOrigin = false;
        }
    }

    static final class WindowEvents {
        private static final long MAX_ENTRY_AGE_MS = 1000;
        private long latest;

        boolean accept(long eventTime) {
            if (eventTime <= 0 || eventTime < latest) return false;
            latest = eventTime;
            return true;
        }

        static boolean fresh(long eventTime, long uptime) {
            return eventTime > 0 && eventTime <= uptime && uptime - eventTime <= MAX_ENTRY_AGE_MS;
        }
    }

    private PageMatcher() {}
}
