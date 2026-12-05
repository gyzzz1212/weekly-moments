package cn.weeklymoments.guard;

/** No text matching: a chat message saying "朋友圈" cannot trigger a block. */
public final class PageMatcher {
    public static final String WECHAT = "com.tencent.mm";
    private static final String SNS = "com.tencent.mm.plugin.sns.ui.";

    public static boolean isWechatPage(String name) {
        if (isMoments(name)) return true;
        return name != null && name.startsWith("com.tencent.mm.") && !name.contains("$")
                && (name.endsWith("UI") || name.endsWith("Activity"));
    }

    public static boolean isPersonal(String name) {
        return isMoments(name) && simpleName(name).startsWith("SnsUserUI");
    }

    public static boolean isMoments(String name) {
        return name != null && (name.startsWith(SNS) || name.startsWith(".plugin.sns.ui."));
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

        boolean update(String name, int windowId) {
            if (!isWechatPage(name)) return false;
            boolean changed = !name.equals(page) || windowId != window;
            page = name;
            window = windowId;
            if (isPersonal(name)) personalOrigin = true;
            else if (!isMoments(name) || isTimeline(name)) personalOrigin = false;
            return changed;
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

    private PageMatcher() {}
}
