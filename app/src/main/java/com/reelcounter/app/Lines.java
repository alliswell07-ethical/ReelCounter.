package com.reelcounter.app;

import java.util.Random;

final class Lines {
    static final String[][] L = {
        {"HUSTLE", "Hustle now. Ride later."},
        {"RAGEBAIT", "Average people scroll. Are you one?"},
        {"ROAST", "Less scrolling. More making."},
        {"ORDER", "Close this. Open your editor."},
        {"CALM", "Focus on one task today."},
        {"ROAST", "That reel won't buy your bike."},
        {"CALM", "Keep the promise you made."},
        {"RAGEBAIT", "Your dream house isn't loading."},
        {"HUSTLE", "Every hour counts. Make it count."},
        {"RAGEBAIT", "Keep scrolling. Others keep winning."},
        {"SOFT", "Progress is progress. Keep going."},
        {"HUSTLE", "Grind in silence. Arrive loud."},
        {"RAGEBAIT", "Your rivals skipped this reel."},
        {"REGRET", "Future you wants this day back."},
        {"RAGEBAIT", "Still here? Others shipped today."},
        {"HUSTLE", "Dreams won't wait. Go."},
        {"ROAST", "Bold of you to dream and doomscroll."},
        {"HUSTLE", "Today decides what you drive later."},
        {"ORDER", "Phone down. Work on."},
        {"SOFT", "You're closer than yesterday."},
        {"ORDER", "Pay today. Dreams are collecting."},
        {"ROAST", "Dreams called. You were scrolling."},
        {"CALM", "Show up, even when it's boring."},
        {"ROAST", "The algorithm loves you. Bills don't."},
        {"ORDER", "Edit one video. Right now."},
        {"CALM", "Do what you said you would."},
        {"SOFT", "Breathe. Then do the next thing."},
        {"HUSTLE", "Dream big. Act bigger."},
        {"ORDER", "Stand up. Start the hardest task."},
        {"REGRET", "Wasted time becomes tomorrow's debt."},
        {"HUSTLE", "Stack hours. Stack wins."},
        {"CALM", "Habits build the life you want."},
        {"ROAST", "Scrolling isn't a skill. Edit."},
        {"SOFT", "One calm hour builds your future."},
        {"REGRET", "Ten years go fast. Use today."},
        {"CALM", "Earn the life you keep imagining."},
        {"REGRET", "A year from now, you'll remember."},
        {"ROAST", "Your future self is unimpressed."},
        {"SOFT", "Small steps still reach the dream."},
        {"ORDER", "No excuses. Open the timeline."},
        {"CALM", "Consistency beats motivation."},
        {"RAGEBAIT", "Your future is buffering. Move."},
        {"SOFT", "Be gentle, but don't stop today."},
        {"REGRET", "Lost hours never come back."},
        {"SOFT", "Quiet work builds loud lives."},
        {"RAGEBAIT", "Someone your age just closed a deal."},
        {"REGRET", "Don't let today become a regret."},
        {"ROAST", "Big dreams, small effort. Fix it."},
        {"ORDER", "Finish one thing before bed."},
        {"CALM", "Start small. Start now."},
        {"HUSTLE", "Work like the keys are in sight."},
        {"RAGEBAIT", "They're building. You're watching."},
        {"SOFT", "Rest if needed. Then get back."},
        {"REGRET", "Regret feels worse than effort."},
        {"ROAST", "Nobody got rich watching reels."},
        {"REGRET", "You'll miss today's hours later."},
        {"ORDER", "Do the work first. Scroll later."},
        {"HUSTLE", "Outwork who you were yesterday."},
        {"CALM", "Discipline is a quiet kind of love."},
        {"HUSTLE", "One edit at a time builds empires."}
    };

    static final String[][] POP = {
        {"Still scrolling?", "Your competition is posting."},
        {"Another one?", "Your dreams are still waiting."},
        {"Really?", "That's how people stay stuck."},
        {"Stop. Think.", "Is this getting you closer?"},
        {"Seriously?", "Your timeline is empty. Reels aren't."},
        {"Again?", "Someone is working while you scroll."},
        {"Hold on.", "Your future is not in this feed."},
        {"One more?", "You said that ten reels ago."},
        {"Really now?", "Your editor is still closed."},
        {"Be honest.", "Is this the life you're building?"}
    };

    static String[] today() {
        long d = java.time.LocalDate.now().toEpochDay();
        return L[(int) (d % L.length)];
    }

    static String[] popup() {
        return POP[new Random().nextInt(POP.length)];
    }
}
