# BAIM PRO — raised robotic gold chassis (27 Dec 2026)
User selected the thick relief, gold metallic mockup, then authorized the whole APK layout revision. The native implementation is an adaptation of the approved artwork, not an embedded mockup or fabricated trading screen.

- Shared RoboticFrameDrawable: cached chamfered shadow, machined gold extrusion, gold bevel, recessed inner rim, and glossy color-coded glass face. Renders inside existing tap bounds with no intrinsic padding and no extra animation.
- BAIM PRO logo and running sholawat have separate gold-framed faces. Existing logo resource, subtitle, white star, running text, Automatic, date/time, robot and speech remain.
- The six tabs, 12 timeframe cards, live quote/forecast panel, Refresh controls and EMA / Ichimoku / indicator / OHLC cards all share the raised skin. Actual trend fills, active selection, blink, all controls and data labels remain. On compact devices the original scroll access, card widths, forecast rows, and gesture behavior are retained rather than squeezing all controls into unreadable cells.
- The chart has a raised full native chassis with a thin separate plot outline; no thick foreground overlay covers the candles or alters scale. All candle/zone/Ichimoku rendering logic is unchanged.
- Market Journey, Indicator Center, Signal Center, News and Notifications use framed native text/cards and preserve text spans, accessibility and click listeners. Native system dialogs remain native for legibility.
- Unit/engine/data/signing/notification/BUY-SELL policy unchanged.
- CI adds raisedGoldPanelsAcrossSixPages: traces actual six page navigation, native card skins and chart chassis in both orientations, saves 12 actual screenshots in ui-screenshots/robotic-4d; checks gold extrusion contrast and interior state color, static pixels, no padding and no chart center fill. Existing full acceptance remains.
- Native build/emulator screenshots must be verified before claiming full visual acceptance.
