package com.lughati3.spite.ui.help

import com.lughati3.spite.model.GameId

/** One headed block of a how-to-play page. Each string in [lines] is rendered as a bullet. */
data class GuideSection(val title: String, val lines: List<String>)

data class Guide(val summary: String, val sections: List<GuideSection>)

fun guideFor(game: GameId): Guide = when (game) {
    GameId.BANK -> BANK
    GameId.SOLITAIRE -> SOLITAIRE
    GameId.FREECELL -> FREECELL
    GameId.HEARTS -> HEARTS
    GameId.CRAZY_EIGHTS -> CRAZY_EIGHTS
    GameId.MEMORY -> MEMORY
    GameId.BEDO -> BEDO
    GameId.RUMMIKUB -> RUMMIKUB
    GameId.UNO -> UNO
    GameId.BALOOT -> BALOOT
}

private val BANK = Guide(
    summary = "A race to empty your Bank — a Spite & Malice / Skip-Bo style game with Jokers and the Taki (تكي) rule.",
    sections = listOf(
        GuideSection("Goal", listOf(
            "Be the first player to play the last card of your Bank (a stack of 10 cards).",
            "The game ends the instant a player plays their final Bank card.",
        )),
        GuideSection("The cards", listOf(
            "108 cards: two standard decks plus 4 Jokers.",
            "A Joker is wild: it can be played anywhere as any card from Ace to King. It can start a pile (as an Ace), continue a pile (as the next rank) or finish a pile (as a King). Jokers on a centre pile show the rank they stand for, e.g. “JOKER (5)”.",
        )),
        GuideSection("Your areas", listOf(
            "Hand — 5 cards, private to you (the AI's hand is face down).",
            "Ground — 5 face-up slots in front of you; each slot already holds one card at the start. Each slot is a stack and only its top card can be played. Under every slot you see small cards for everything that is covered, nearest first — the first one is what comes back when the top card is played. Both players' covered cards are always visible, so there is nothing to memorise.",
            "Bank — 10 cards; only the top card is face up. When it is played the next card is revealed.",
            "Centre piles — only 3 shared piles can be open at a time. Both players build them from Ace up to King, in any suit. A pile slot is free again once its pile reaches King.",
            "Draw pile — the face-down deck. When it runs out, the finished (King) piles are shuffled back into it.",
        )),
        GuideSection("Your turn", listOf(
            "1. You automatically draw until you hold 5 cards.",
            "2. Play as many cards as you like onto the centre piles. A pile starts with an Ace (or a Joker) and goes up one rank at a time: A, 2, 3 … K. When a pile reaches King it is cleared.",
            "3. You may play from your hand, from the top of any ground slot, or from the top of your Bank.",
            "4. Empty hand: if you use up all the cards in your hand before you Taki, you immediately draw 5 new cards and keep playing — your turn does not end.",
        )),
        GuideSection("Stopping your turn: fill, then Taki (تكي)", listOf(
            "You can't end your turn while any of your 5 ground slots is empty. First put cards from your hand into the empty slots (this does not end your turn).",
            "If you run out of hand cards while filling, you draw 5 more at once and carry on, exactly as above.",
            "Once all 5 ground slots hold a card, you end your turn with a Taki: place one card from your hand on top of any ground slot. It covers the card beneath it, which is blocked until the top card is played away.",
            "As soon as the Taki card is down, the turn passes to your opponent.",
        )),
        GuideSection("How to play it on screen", listOf(
            "Tap a card (hand, ground top or Bank top). Centre piles that accept it light up green; tap one to play it.",
            "To stop, press the amber button. With empty ground slots it says “Fill ground”: tap a hand card, then an empty slot. When the ground is full it says “End Turn · Taki”: tap a hand card, then the slot to cover.",
            "Press the button again to cancel and go back to playing.",
            "2-player mode: the device is passed between turns; a cover screen hides each player's hand until they tap “I'm ready”.",
        )),
        GuideSection("Tips", listOf(
            "Bank cards are your goal — build piles so that your Bank's top card becomes playable.",
            "Cover high or useless cards when you Taki, and keep low cards (Aces, 2s, 3s) on top where you can reach them.",
            "Save Jokers for unlocking a Bank card or chaining several plays. The AI does the same.",
            "Don't cover a card you need soon; a covered card can't be used until the card on top is gone.",
            "With just 3 piles, every pile you advance matters: watch your opponent's Bank card (it is face up) and avoid building a pile up to exactly the rank they need.",
            "Likewise you can hold back Aces and keep the piles busy so your opponent can't start a new pile for their own Ace.",
        )),
        GuideSection("Playing the computer: Easy or Hard", listOf(
            "Easy — a solid opponent. It plans each turn several cards ahead, saves its Jokers for when they pay off and avoids handing you your Bank card.",
            "Hard — everything Easy does, plus it counts cards: it knows which cards are still hidden, estimates how likely you are to hold the exact card you need, and plays to stop you. It protects the cards it needs for its own Bank, stacks its ground tidily and presses harder as your Bank runs down.",
            "Neither AI ever looks at the draw pile or at your hand — they only use what a person at the table can see.",
        )),
        GuideSection("Stalemate", listOf(
            "If the draw pile is empty and nobody can play any more (four turns in a row end in a pass), the game ends. The player with fewer cards left in their Bank wins; equal Banks is a draw. This is very rare.",
        )),
    ),
)

private val SOLITAIRE = Guide(
    summary = "Klondike — the classic solitaire. Build the four suits up from Ace to King.",
    sections = listOf(
        GuideSection("Goal", listOf(
            "Move all 52 cards to the four foundation piles at the top right, one pile per suit, in order from Ace to King.",
        )),
        GuideSection("The layout", listOf(
            "Tableau — 7 columns. Column 1 starts with 1 card, column 2 with 2 … column 7 with 7. Only the top card of each column starts face up.",
            "Stock — the face-down draw pile (top left). Waste — the cards you have turned over from the stock.",
            "Foundations — four piles, one per suit (♠ ♥ ♦ ♣), built Ace, 2, 3 … King.",
        )),
        GuideSection("Rules", listOf(
            "On the tableau, build downwards in alternating colours: a red 6 goes on a black 7, a black 6 goes on a red 7.",
            "You can move a card, or a whole face-up run of cards, from one column to another if the bottom card of the run fits.",
            "Only a King (with its run) can be moved into an empty column.",
            "When you move the last face-up card from a column, the card underneath is turned face up.",
            "Tap the stock to turn over 1 card (or 3 in Draw 3 mode) onto the waste; the top waste card can be played. When the stock is empty, tap it to turn the waste over and go through it again.",
            "A card can move back from a foundation to the tableau if that helps you.",
        )),
        GuideSection("Controls", listOf(
            "Drag a card (or a run) and drop it on a column or foundation. Illegal drops snap back.",
            "Or tap a card, then tap where it should go; possible targets are highlighted. Tap a selected card again to send it to its foundation.",
            "Undo takes back your last move (as many times as you like). “Auto ▲” sends every card that can go up to the foundations. “Draw 1 / Draw 3” switches the difficulty (and starts a new game). “New” deals again.",
        )),
        GuideSection("Tips", listOf(
            "Uncover face-down cards first — they hold the cards you need.",
            "Don't rush Aces and 2s to the foundations if you need them as places for other cards; but move them up when nothing needs them.",
            "Try to empty a column early so a King can move in.",
            "Not every Klondike deal can be won, especially in Draw 3 mode.",
        )),
    ),
)

private val FREECELL = Guide(
    summary = "FreeCell — all 52 cards are dealt face up, so skill decides almost every game.",
    sections = listOf(
        GuideSection("Goal", listOf(
            "Move all 52 cards to the four foundation piles (one per suit), in order from Ace to King.",
        )),
        GuideSection("The layout", listOf(
            "Eight cascades (columns) holding all the cards face up: the first four have 7 cards, the last four have 6.",
            "Four free cells (top left): each can hold exactly one card as a temporary parking spot.",
            "Four foundations (top right): one pile per suit, built Ace, 2, 3 … King.",
        )),
        GuideSection("Rules", listOf(
            "Only the bottom (available) card of a cascade can be moved on its own.",
            "On a cascade, build downwards in alternating colours: a red 6 goes on a black 7.",
            "A free cell holds one card. Park a card there when you need to reach the one under it, and move it back later.",
            "You may move a run of cards (descending, alternating colours) in one go — but only as many as your empty free cells and empty columns allow: (empty free cells + 1) × 2 for each empty column. Moving to an empty column does not count that column.",
            "Any card can be moved into an empty column.",
        )),
        GuideSection("Controls", listOf(
            "Tap a card, then tap its destination (a cascade, a free cell or a foundation). Valid targets are highlighted.",
            "Tap a selected card again to send it to a foundation, or — if it can't go up — to the first free cell.",
            "Undo takes back moves. “Auto ▲” sends every card that can go up to the foundations. “New” deals a fresh game.",
        )),
        GuideSection("Deal levels", listOf(
            "“Deals: Normal” gives an ordinary random deal. “Deals: Hard” picks from 60 deals that a solver found to be winnable but unusually tricky (they need far more searching than a typical deal). You still have 4 free cells.",
            "Every deal has a number shown in the status line, so you can tell which one you are on.",
        )),
        GuideSection("Tips", listOf(
            "Keep free cells empty as long as you can — they are your most valuable resource.",
            "Make empty columns; they are even more powerful than free cells.",
            "Look at where the Aces and 2s are buried and dig for them early.",
            "Think a few moves ahead before parking a card: a full set of free cells usually means you are stuck.",
        )),
    ),
)

private val HEARTS = Guide(
    summary = "Hearts — a trick-taking game for four where you want to take as few points as possible.",
    sections = listOf(
        GuideSection("Goal", listOf(
            "Finish with the lowest score. You play against three AI players (West, North and East).",
            "The game ends when any player reaches 100 points; the player with the fewest points wins.",
        )),
        GuideSection("Points", listOf(
            "Every heart you take in a trick is worth 1 point.",
            "The Queen of Spades (♠Q) is worth 13 points.",
            "That makes 26 points in every round. Taking nothing is a perfect round.",
            "Shooting the moon: if one player takes all 13 hearts AND the Queen of Spades, that player scores 0 and everyone else scores 26.",
        )),
        GuideSection("A round", listOf(
            "Each player is dealt 13 cards. Before play, in rounds 1–3 everyone passes 3 cards: left (round 1), right (round 2), across (round 3). Round 4 has no passing, then the cycle repeats.",
            "Pick 3 cards (usually your highest or most dangerous ones: Queen of Spades, high spades, high hearts) and press “Pass”.",
            "The player holding the 2 of clubs leads the first trick with it.",
        )),
        GuideSection("Playing tricks", listOf(
            "Players take turns clockwise, each playing one card. You must follow the suit that was led if you can.",
            "If you can't follow suit you may play anything — a great time to get rid of hearts or the Queen of Spades.",
            "The highest card of the suit that was led wins the trick (Ace is high). The winner takes the cards and leads the next trick.",
            "No points may be played on the very first trick unless you have nothing else.",
            "You can't lead a heart until hearts have been broken, meaning a heart has been played in an earlier trick — unless you hold only hearts.",
        )),
        GuideSection("On screen", listOf(
            "Tap a card to lift it, tap it again to play it. Cards you can't legally play right now are dimmed, and a message tells you why if you try.",
            "The scoreboard at the top shows each player's total and the points taken so far this round; the gold chip marks whose turn it is.",
            "After each round a table shows the round and total scores.",
        )),
        GuideSection("Tips", listOf(
            "Get rid of the Queen of Spades, or pass it on, unless you hold plenty of low spades to protect yourself.",
            "Try to “duck”: play a card lower than the current winner so someone else takes the points.",
            "Void a suit early (play it out) so you can discard hearts on others' tricks later.",
            "Watch the scores: if someone has taken lots of points, they may be going for the moon.",
        )),
    ),
)

private val CRAZY_EIGHTS = Guide(
    summary = "Crazy Eights — get rid of all your cards before the AI does.",
    sections = listOf(
        GuideSection("Goal", listOf("Be the first to play every card in your hand.")),
        GuideSection("Setup", listOf(
            "A standard 52-card deck. You and the AI get 7 cards each. One card is turned face up to start the discard pile (never an 8).",
        )),
        GuideSection("Your turn", listOf(
            "Play a card that matches the top card of the discard pile by suit or by rank. For example, on the 7♥ you can play any heart or any 7.",
            "8s are wild: you can play an 8 on any card, and you then choose which suit must be played next. The chosen suit is shown beside the discard pile.",
            "If you have no playable card you must draw: tap the draw pile. You can draw several times until you get a playable card. You can't draw while you hold a playable card.",
            "If the draw pile runs out, the discard pile (except its top card) is shuffled to make a new one. If there are no cards left to draw, you pass.",
        )),
        GuideSection("On screen", listOf(
            "Tap a card in your hand to play it. Cards you can't play are dimmed.",
            "If you play an 8, a dialog asks you to choose a suit.",
            "A message under the table says what the AI just did.",
        )),
        GuideSection("Tips", listOf(
            "Keep 8s for emergencies — they are your only guaranteed play.",
            "Choose the suit you hold the most of when you play an 8.",
            "Play off your high-numbered cards and your longest suits first.",
        )),
    ),
)

private val MEMORY = Guide(
    summary = "Memory — a concentration game. Flip cards two at a time and find the matching pairs.",
    sections = listOf(
        GuideSection("Goal", listOf(
            "Find every matching pair using as few moves — and as little time — as you can.",
        )),
        GuideSection("Rules", listOf(
            "All cards start face down. On each move you flip two cards.",
            "Two cards match when they have the same rank and the same colour, e.g. the 7♥ and the 7♦ (both red 7s) or the K♠ and the K♣ (both black kings).",
            "If they match, they stay face up (outlined in gold). If not, they turn back over after a moment — remember where they were!",
            "The game ends when every pair has been found.",
        )),
        GuideSection("Levels", listOf(
            "Easy — 8 pairs (16 cards).",
            "Medium — 12 pairs (24 cards).",
            "Hard — 18 pairs (36 cards).",
            "Tap a level to start a new game at that size. Your best result (fewest moves) is kept separately for each level in History.",
        )),
        GuideSection("Controls", listOf(
            "Tap a card to flip it. The counters at the top show your moves, the pairs found and the elapsed time (it starts at your first flip).",
        )),
        GuideSection("Tips", listOf(
            "A perfect game on Easy takes 8 moves, but that needs luck. Aim to remember at least the cards you've already seen.",
            "Work through the board in a systematic order for your first flips so you build a map in your head.",
            "When you see the first card of a pair you already know, flip it first, then its partner.",
        )),
    ),
)

private val BEDO = Guide(
    summary = "Bedo is a card-arranging game for 2 to 5 players. Arrange all of your cards into sets yourself, then declare your win before anyone else.",
    sections = listOf(
        GuideSection("Goal", listOf(
            "Be the first player to hold 11 cards that are all arranged into sets, and to declare it.",
            "Winning is never automatic: you press the “Declare win” button. If your cards are not really all in sets, your declaration is rejected and the game goes on.",
        )),
        GuideSection("The cards", listOf(
            "Two standard decks plus 4 Jokers: 108 cards.",
            "A Joker is wild. It can stand in for any card in a set, and a set may contain any number of Jokers.",
        )),
        GuideSection("What is a set?", listOf(
            "A set has 3 or more cards and is one of two kinds:",
            "A run — cards of the same suit in order, such as 4♥ 5♥ 6♥ 7♥. Runs go A 2 3 … K, or 2 3 … K A: the Ace can be at either end but a run never wraps round (K A 2 is not a run).",
            "A group — cards of the same number in different suits, such as 9♠ 9♥ 9♣. A group can't repeat a suit, so it has at most 4 cards.",
            "Every card belongs to just one set.",
        )),
        GuideSection("Setting up", listOf(
            "Everyone is dealt 10 cards, except the player who starts, who gets 11. The rest of the cards form the side pile, face down.",
            "On the setup screen choose 2 to 5 seats. Each seat is a person (pass & play on the same device), an Easy AI or a Hard AI.",
        )),
        GuideSection("Taking turns", listOf(
            "The first player has 11 cards and starts by throwing one card on the ground (the heap of face-up cards in the middle).",
            "After that, each turn has two steps:",
            "1. Take a card — either the card the previous player just threw on the ground, or the top card of the side pile.",
            "2. You now hold 11 cards. If they are all arranged into sets, press “Declare win”. Otherwise throw one card on the ground, which leaves you with 10.",
            "A false declaration is rejected — nothing happens to you, but it tells everyone you were not ready. You still have to throw a card.",
            "If you took the card from the ground you may not throw that same card straight back; you must throw a different one.",
            "If the side pile runs out, the ground (except its top card) is shuffled to make a new one.",
        )),
        GuideSection("Arranging your hand", listOf(
            "The game does not arrange your cards or tell you which are in sets: that is your job. Cards start sorted in one row.",
            "Drag a card to move it. Drop it on another card to put it next to that card, in the same group. Drop it above the row of cards to start a new group. Group your cards however you like — your groups are only for you.",
            "“Sort by suit” and “Sort by number” put all your cards back in one sorted row.",
            "A card you take starts in a group of its own, outlined in green, for you to place.",
        )),
        GuideSection("On screen", listOf(
            "To take a card, tap the ground or the side pile — or slide the top card into your hand. They light up when it is your turn.",
            "To throw a card, drag it onto the ground, or tap it to lift it and press “Throw selected card”.",
            "“Declare win” is the button beside the piles. It works only after you have taken a card.",
            "The ground is a heap, just like on a real table: the latest throw is on top and the ones before it can be seen underneath.",
            "Opponents show how many cards they hold, plus the cards they took from the ground — those are visible to everyone.",
            "With several people on one device, a cover screen hides each hand until the next person taps “I'm ready”.",
        )),
        GuideSection("Easy and Hard AI", listOf(
            "Easy takes the ground card only if it lets more of its cards form sets, and throws the card that helps it least. It declares as soon as its cards are all in sets.",
            "Hard counts cards: it knows which ones are still hidden, works out how likely its next draw is to finish its hand, and compares the ground card with an average card from the side. It also avoids throwing a card that would complete a set for an opponent, using the cards they have visibly picked up.",
            "Neither AI ever looks at the side pile or at another player's hand, and neither can declare falsely.",
        )),
        GuideSection("Tips", listOf(
            "Jokers and cards in the middle of a run are valuable. Throw lone high cards and cards that don't go with anything.",
            "Keep pairs and near-runs (like 6♦ 8♦) — one card from the ground or the side completes them.",
            "Watch what others pick up from the ground, and try not to throw them the card they need.",
            "Check your groups carefully before declaring: all 11 cards must be in sets.",
        )),
    ),
)

private val RUMMIKUB = Guide(
    summary = "Rummikub is a tile game for 2 to 4 players. Build runs and groups on the table and be the first to get rid of all the tiles on your rack.",
    sections = listOf(
        GuideSection("Goal", listOf(
            "Be the first player to play every tile from your rack onto the table.",
            "If the pool is empty and nobody can play any more, the player with the lowest rack total wins.",
        )),
        GuideSection("The tiles", listOf(
            "106 tiles: the numbers 1 to 13 in four colours (black, blue, red, orange), two of each, plus 2 Jokers.",
            "Everyone gets 14 tiles on their rack. The rest are the pool, face down.",
            "A Joker is wild: it stands in for any tile.",
        )),
        GuideSection("Melds", listOf(
            "The table is made of melds. A meld is either:",
            "A run — 3 or more tiles of the same colour in number order, such as blue 4-5-6-7. The 1 is always the lowest tile: 12-13-1 is not a run.",
            "A group — 3 or 4 tiles of the same number in different colours, such as 9 black, 9 blue, 9 red.",
            "A meld may contain Jokers (for example red 5, Joker, red 7).",
        )),
        GuideSection("Your turn", listOf(
            "On your turn you either play or draw.",
            "Play: lay down tiles from your rack. You may also rearrange the tiles already on the table in any way you like — split runs, move tiles between melds, and so on — as long as, when you finish, every meld on the table is valid, no tile has been taken off the table, and at least one tile came from your rack.",
            "Draw: if you can't or don't want to play, take one tile from the pool. That ends your turn (any changes you tried on the table are put back).",
            "If you take a Joker out of a meld you must use it again in the same turn, because no tile may leave the table.",
        )),
        GuideSection("Your first play (opening)", listOf(
            "Before you have played anything, your first play must be worth at least 30 points, made only from tiles on your own rack.",
            "Points are the numbers on the tiles; a Joker counts as the tile it stands for. Several melds can add up to 30 (for example 4-5-6 of one colour is 15 plus 8-9-10 is 27).",
            "On that first play you may not add to or change the melds already on the table. After it, you can rearrange freely on later turns.",
        )),
        GuideSection("On screen", listOf(
            "Tap tiles to pick them up (you can pick up several, on the table or on your rack). Then tap a meld to put them there, or tap “+ New meld” to start a new one.",
            "Melds you have changed are outlined in green when they are valid and in red when they are not. A message tells you what is wrong. Tiles you placed this turn have a green edge.",
            "“Back to rack” returns tiles you placed this turn. “Undo changes” puts the whole table back as it was at the start of your turn.",
            "When the message bar is clear, press “Play this arrangement”. Or press “Draw a tile”.",
            "With several people on one device, a cover screen hides each rack until the next person taps “I'm ready”.",
        )),
        GuideSection("Easy and Hard AI", listOf(
            "Easy opens with 30 points from its rack, adds single tiles to melds on the table and lays down new melds. It never rearranges the table, so it often has to draw.",
            "Hard looks at all the tiles on the table together with its rack and searches for the rearrangement that gets the most of its tiles out. It splits runs, borrows tiles from melds and keeps its Jokers unless using one pays off.",
        )),
        GuideSection("Tips", listOf(
            "Look for tiles on the table that could be used to complete a new meld if you rearrange: a long run can often be split in two to free a tile for a group.",
            "Keep your Jokers for when they let you empty your rack or complete an opening.",
            "Open as early as you can: until you have opened you cannot use any tile on the table.",
            "Don't be afraid to draw: you can always try again next turn.",
        )),
    ),
)

private val UNO = Guide(
    summary = "Uno is a colour-matching game for 2 to 6 players. Be the first to play your last card.",
    sections = listOf(
        GuideSection("Goal", listOf("Be the first player to get rid of every card in your hand.")),
        GuideSection("The cards", listOf(
            "108 cards in four colours (red, yellow, green, blue): one 0 and two each of 1 to 9, Skip, Reverse and Draw Two in every colour, plus 4 Wild and 4 Wild Draw Four cards.",
            "Everyone starts with 7 cards. One card is turned over to start the discard pile (a Wild Draw Four is never the start card; if the start card is an action card it affects the first player).",
        )),
        GuideSection("Your turn", listOf(
            "Play one card that matches the top card: the same colour, the same number, or the same symbol (for example a Skip on a Skip). A Wild goes on anything.",
            "If you can't play, draw one card from the draw pile. If that card can be played you may play it straight away, or keep it and pass.",
            "You may only draw when you have nothing to play.",
        )),
        GuideSection("Action cards", listOf(
            "Skip — the next player misses their turn.",
            "Reverse — the direction of play changes. With two players it works like a Skip.",
            "Draw Two — the next player draws 2 cards and misses their turn.",
            "Wild — choose the colour that must be matched next.",
            "Wild Draw Four — choose the colour; the next player draws 4 cards and misses their turn. You may only play it when you have no card of the colour to match.",
        )),
        GuideSection("Saying UNO", listOf(
            "When you play your second-to-last card you must say UNO: press the “UNO!” button just before you play it.",
            "If you forget and the AIs at the table notice, you draw 2 cards as a penalty. Easy AIs often miss it; Hard AIs never do. The AIs never forget themselves.",
        )),
        GuideSection("On screen", listOf(
            "Cards you can play are outlined in green; the others are dimmed. Tap a card to play it. For a Wild, a window asks which colour you want.",
            "The coloured circle shows the colour to match (it can differ from the top card after a Wild). The draw pile lights up when you have to draw.",
            "Opponents show how many cards they hold; “UNO!” appears when they are down to one.",
            "With several people on one device, a cover screen hides each hand until the next person taps “I'm ready”.",
        )),
        GuideSection("Easy and Hard AI", listOf(
            "Easy plays any legal card and names the colour it holds most of.",
            "Hard plays more carefully: it keeps the table on colours it has plenty of and ones the next player was seen unable to match, saves Wilds, and hits with Skips and Draw cards when the next player is nearly out.",
        )),
        GuideSection("Tips", listOf(
            "Keep a Wild for when you are stuck, or to stop a player who is about to win.",
            "Watch who draws: a player who had to draw has no card of the colour that was being matched.",
            "Don't play your last matching colour if you can help it: you may have to draw next turn.",
        )),
    ),
)

private val BALOOT = Guide(
    summary = "بلوت — the Saudi trick-taking game for two teams of two: you and your AI partner against two opponents.",
    sections = listOf(
        GuideSection("Goal", listOf(
            "Your team (you and the player across the table) plays against the other two. Win tricks worth more points than the other team in each round; the first team to reach 152 game points wins.",
        )),
        GuideSection("The cards", listOf(
            "A 32-card pack: 7, 8, 9, 10, J, Q, K, A in four suits.",
            "In a plain suit (and in Sun) the order is A, 10, K, Q, J, 9, 8, 7 and the points are A 11, 10 = 10, K 4, Q 3, J 2.",
            "In the trump suit of a Hakam round the order is J, 9, A, 10, K, Q, 8, 7 and the points are J 20, 9 = 14, A 11, 10 = 10, K 4, Q 3.",
            "The last trick of the round is worth 10 more.",
        )),
        GuideSection("Dealing and bidding", listOf(
            "Each player gets 5 cards and one card is turned up on the table (the floor card). Bidding goes counter-clockwise starting next to the dealer.",
            "Round one: say Hakam (the floor card's suit becomes trump), Sun (no trump) or Pass. A Sun bid beats a Hakam bid.",
            "If everyone passes, a second round starts: now Hakam can be any suit except the floor card's suit. If everyone passes again the cards are redealt.",
            "The buyer takes the floor card; everyone is then dealt up to 8 cards.",
        )),
        GuideSection("Playing", listOf(
            "The player after the dealer leads. You must follow the suit led if you can; the highest card of that suit wins, unless a trump was played (Hakam).",
            "Hakam: if you cannot follow suit you must play a trump — and a higher trump than any already on the table if you can — unless your partner is currently winning the trick. Leading trump also forces others to go higher if they can.",
            "Sun: no trump; if you cannot follow suit you may play anything.",
            "The winner of a trick leads the next one. In the app, tap a card to lift it and tap it again to play; cards you may not play are dimmed.",
        )),
        GuideSection("Scoring", listOf(
            "Card points plus 10 for the last trick are totalled for each team. In Hakam a round is worth 162 points (about 16 game points), in Sun 130 points which count double (about 26 game points). Points are divided by 10 and rounded (6 and over rounds up).",
            "The team that bought must score more than the other team. If it does not, it gets nothing and the other team scores everything — so bid carefully.",
            "Kaboot: a team that wins all 8 tricks scores 25 game points in Hakam or 44 in Sun.",
        )),
        GuideSection("Projects", listOf(
            "Special combinations in your first 8 cards score bonus points. They are declared automatically and shown after the first trick.",
            "Sira: three cards in a row of one suit (20). Fifty: four in a row (50). Hundred: five in a row, or four of a kind among 10, J, Q, K, A (100). Four aces in Sun are worth 200.",
            "Only the team with the best project counts its projects. Baloot (the King and Queen of trump in Hakam, 20) always counts for the team that holds it.",
        )),
        GuideSection("AI levels", listOf(
            "Easy partners and opponents bid on a rough feel and play legal cards without much planning.",
            "Hard ones count cards, lead their master cards, draw trumps for their team, feed points to a winning partner and win tricks as cheaply as possible. Use the “AI” button to switch (it starts a new game).",
        )),
    ),
)
