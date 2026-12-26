package me.khanamir.nishan.core

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What an Anganwadi worker photographs. The id is stored, the name is shown in the chosen language. */
data class Activity(val id: String, val en: String, val hi: String)

object Activities {
    val all = listOf(
        Activity("open", "Centre opened", "केंद्र खुला"),
        Activity("ecce", "Pre-school learning", "शाला पूर्व शिक्षा"),
        Activity("hcm", "Hot cooked meal", "गर्म पका भोजन"),
        Activity("thr", "Take-home ration", "टेक होम राशन वितरण"),
        Activity("growth", "Growth check", "वृद्धि निगरानी"),
        Activity("visit", "Home visit", "गृह भेंट"),
        Activity("health", "Health and vaccination day", "स्वास्थ्य एवं टीकाकरण दिवस"),
        Activity("event", "Community event", "सामुदायिक गतिविधि"),
        Activity("clean", "Cleaning and hygiene", "साफ-सफाई"),
        Activity("garden", "Nutrition garden", "पोषण वाटिका"),
        Activity("meeting", "Meeting or training", "बैठक / प्रशिक्षण"),
        Activity("other", "Other work", "अन्य कार्य"),
    )
    val daily = listOf("open", "ecce", "hcm")
    fun name(id: String, hi: Boolean): String = all.firstOrNull { it.id == id }?.let { if (hi) it.hi else it.en } ?: id
}

object Words {
    var hi by mutableStateOf(true)
    val locale: Locale get() = if (hi) Locale("hi", "IN") else Locale.ENGLISH
    fun date(p: String, t: Long): String = SimpleDateFormat(p, locale).format(Date(t))

    val dict = mapOf(
        // first run
        "Photos that say where and when." to "आंगनवाड़ी की फोटो डायरी: कब, कहाँ और कौन सा काम।",
        "Camera" to "कैमरा", "To take the photo." to "फोटो लेने के लिए।", "Precise location" to "सही लोकेशन",
        "To stamp the address, map and coordinates. Used only while the app is open." to "फोटो पर पता, नक्शा और निर्देशांक लगाने के लिए। सिर्फ़ ऐप खुला होने पर इस्तेमाल होती है।",
        "No account, no ads" to "न अकाउंट, न विज्ञापन",
        "Photos stay on your phone. The internet is used only for the map, address and weather." to "फोटो आपके फ़ोन में ही रहती हैं। इंटरनेट सिर्फ़ नक्शे, पते और मौसम के लिए चाहिए।",
        "Allow and start" to "अनुमति दें और शुरू करें",
        "The camera is still blocked. If Android does not ask again, allow it in the app's settings." to "कैमरा अभी बंद है। अगर फ़ोन दोबारा न पूछे, तो ऐप की सेटिंग में अनुमति दें।",
        "Open app settings" to "ऐप सेटिंग खोलें",
        "Your centre" to "आपका केंद्र", "This goes on every photo and report. You can change it later." to "यह हर फोटो और रिपोर्ट पर आएगा। बाद में बदल सकते हैं।",
        "Centre name" to "केंद्र का नाम", "Centre code" to "केंद्र कोड", "Your name" to "आपका नाम", "Continue" to "आगे बढ़ें", "Fill later" to "बाद में भरेंगे",
        "This is not a government app and does not send anything to Poshan Tracker." to "यह सरकारी ऐप नहीं है और पोषण ट्रैकर में कुछ नहीं भेजता।",
        // camera
        "Work" to "काम", "Stamp" to "स्टैम्प", "Filter" to "फ़िल्टर", "Details" to "विवरण", "Take photo" to "फोटो लें", "Switch camera" to "कैमरा बदलें",
        "Open photos" to "फोटो देखें", "Photos" to "फोटो", "Settings" to "सेटिंग", "Grid" to "ग्रिड", "Show the last photo from here" to "यहाँ की पिछली फोटो दिखाएँ",
        "Turn on location" to "लोकेशन चालू करें", "Test location in use" to "नकली लोकेशन चालू है", "Finding you" to "लोकेशन खोज रहे हैं",
        "improving" to "सुधर रही है", "Rough" to "अनुमानित", "Change what it shows" to "क्या दिखे, यह बदलें",
        "The camera could not start. Close other camera apps and try again." to "कैमरा शुरू नहीं हुआ। दूसरे कैमरा ऐप बंद करके फिर कोशिश करें।",
        "The photo could not be taken. Try again." to "फोटो नहीं ली जा सकी। फिर कोशिश करें।",
        "People present" to "उपस्थित संख्या", "Note" to "टिप्पणी", "This place" to "यह जगह", "Name this place" to "जगह को नाम दें", "Saved place" to "सेव की गई जगह",
        "Flash" to "फ़्लैश", "Timer" to "टाइमर", "Photo shape" to "फोटो का आकार",
        // location help
        "Allow location" to "लोकेशन की अनुमति दें", "Allow precise location" to "सटीक लोकेशन की अनुमति दें", "No location yet. Tap for help" to "लोकेशन नहीं मिली, मदद के लिए दबाएँ",
        "Waiting for the location" to "लोकेशन का इंतज़ार है, फ़ोन वहीं रखें", "Saved without a location" to "फोटो बिना लोकेशन के सेव हुई",
        "Location" to "लोकेशन", "Location switch" to "लोकेशन बटन", "Permission" to "अनुमति", "Google location" to "Google लोकेशन", "Satellites" to "सैटेलाइट", "Position now" to "अभी की लोकेशन",
        "On" to "चालू", "Off" to "बंद", "Precise" to "सटीक", "Only approximate" to "सिर्फ़ अनुमानित", "Not allowed" to "अनुमति नहीं", "Available" to "उपलब्ध", "Not on this phone" to "इस फ़ोन में नहीं", "Not found yet" to "अभी नहीं मिली",
        "Turn on" to "चालू करें", "Allow" to "अनुमति दें", "Search again" to "फिर से खोजें", "Close" to "वापस जाएँ", "Location settings" to "लोकेशन सेटिंग",
        "Indoors, stand near a window or step outside for a minute. Keep Wi-Fi switched on, even if it is not connected." to "घर के अंदर हों तो खिड़की के पास या एक मिनट के लिए बाहर जाएँ। Wi-Fi चालू रखें, चाहे वह जुड़ा न हो।",
        // naming
        "New photos taken here show this name and go into its own folder." to "यहाँ ली गई नई फोटो पर यह नाम आएगा और वे इसके अलग फ़ोल्डर में जाएँगी।",
        "Name" to "नाम", "How far it reaches" to "कितनी दूर तक", "Save place" to "जगह सेव करें", "Cancel" to "रद्द करें", "Anganwadi centre" to "आंगनवाड़ी केंद्र",
        // library
        "Today" to "आज", "Places" to "जगह", "Dates" to "तारीख", "Map" to "नक्शा", "Search" to "खोजें", "Back" to "वापस",
        "Stamp photos from the gallery" to "गैलरी की फोटो पर स्टैम्प लगाएँ", "Check a photo's seal" to "फोटो की जाँच करें", "Download these" to "इन्हें डाउनलोड करें",
        "Select all" to "सब चुनें", "Share" to "भेजें", "Download as" to "डाउनलोड करें", "Delete" to "हटाएँ", "Work, place, note or date" to "काम, जगह, टिप्पणी या तारीख",
        "Add now" to "अभी जोड़ें", "No photos yet" to "अभी कोई फोटो नहीं", "Take one and it will be filed here by state, area and place." to "फोटो लें, वह राज्य, क्षेत्र और जगह के हिसाब से यहाँ रहेगी।",
        "Open camera" to "कैमरा खोलें", "Nothing found" to "कुछ नहीं मिला", "Address pending" to "पता बाकी है", "No location" to "लोकेशन नहीं", "Not filed yet" to "अभी पता नहीं जुड़ा",
        "Saved in Download/Phulwari, then ready to share." to "Download/Phulwari में सेव होगी, फिर भेज सकते हैं।", "Photo report" to "फोटो रिपोर्ट",
        "This removes the photo from your phone's gallery too, along with the clean copy. It cannot be undone." to "फोटो गैलरी से भी हट जाएगी और उसकी बिना स्टैम्प वाली कॉपी भी। इसे वापस नहीं लाया जा सकता।", "Keep" to "रहने दें",
        "Today's work" to "आज का काम", "Other work today" to "आज का दूसरा काम", "Tap to take the photo" to "फोटो लेने के लिए दबाएँ", "Month report" to "महीने की रिपोर्ट",
        "Which month?" to "कौन सा महीना?", "A PDF with a summary table and one photo of each work a day." to "PDF में सारांश तालिका और हर दिन के हर काम की एक फोटो।",
        // photo
        "Position" to "निर्देशांक", "tap to copy" to "कॉपी करने के लिए दबाएँ", "Position copied" to "निर्देशांक कॉपी हुए", "Time from" to "समय का स्रोत", "Accuracy" to "सटीकता", "Facing" to "दिशा",
        "Height" to "ऊँचाई", "Weather" to "मौसम", "Taken by" to "फोटो ली", "Folder" to "फ़ोल्डर", "Centre" to "केंद्र", "Present" to "उपस्थित",
        "The phone was using a test (mock) location." to "फ़ोन में नकली लोकेशन चालू थी।", "Imported from the gallery, so it has no seal." to "गैलरी से ली गई है, इसलिए इस पर सील नहीं है।",
        "Edit" to "बदलें", "Go there" to "रास्ता", "No clean copy was kept, so this photo cannot be edited" to "बिना स्टैम्प वाली कॉपी नहीं है, इसलिए इसे बदला नहीं जा सकता",
        "Save" to "सेव करें", "Saving" to "सेव हो रही है", "Hold the photo to see the original" to "असली फोटो देखने के लिए दबाकर रखें", "Tap a face to hide it. Tap again to show it." to "चेहरा छिपाने के लिए उस पर दबाएँ। दोबारा दबाने पर दिखेगा।",
        "Faces" to "चेहरे", "Adjust" to "रोशनी", "Text" to "लिखावट", "Light" to "रोशनी", "Contrast" to "गहराई", "Colour" to "रंग", "Warmth" to "गर्माहट",
        "Hiding size" to "छिपाने का आकार", "Show all faces" to "सब चेहरे दिखाएँ", "Hide faces before sharing photos of children outside your work." to "बच्चों की फोटो काम के बाहर भेजने से पहले चेहरे छिपाएँ।",
        // check
        "Check a photo" to "फोटो की जाँच", "Every photo taken in this app is sealed with a key kept inside this phone. Pick a photo to see if its picture, time or position was changed afterwards." to "इस ऐप से ली गई हर फोटो पर फ़ोन की अपनी सील लगती है। फोटो चुनकर देखें कि बाद में उसकी तस्वीर, समय या लोकेशन बदली गई या नहीं।",
        "Pick a photo" to "फोटो चुनें", "Checking" to "जाँच हो रही है", "That file could not be read." to "फ़ाइल पढ़ी नहीं जा सकी।", "No seal" to "सील नहीं है",
        "This photo was not taken in this app, or an app such as WhatsApp compressed it and removed the seal. Send photos as a document to keep it." to "यह फोटो इस ऐप से नहीं ली गई, या WhatsApp जैसे ऐप ने इसे छोटा करके सील हटा दी। सील रखने के लिए फोटो को डॉक्यूमेंट के रूप में भेजें।",
        "Changed" to "बदली गई है", "The picture is not the one that was sealed." to "यह वह तस्वीर नहीं है जिस पर सील लगी थी।", "Original" to "असली", "Unchanged since this phone sealed it." to "इस फ़ोन की सील लगने के बाद से नहीं बदली।",
        "Unchanged, other phone" to "नहीं बदली, दूसरा फ़ोन", "The file matches its seal, but another phone made it. Only that phone can confirm the seal is its own." to "फ़ाइल अपनी सील से मेल खाती है, पर सील दूसरे फ़ोन की है। उसकी पुष्टि वही फ़ोन कर सकता है।",
        "Sealed facts" to "सील में दर्ज जानकारी", "Phone" to "फ़ोन", "Taken with a test (mock) location" to "नकली लोकेशन के साथ ली गई", "Stamp, filter or note was edited in the app after it was taken" to "फोटो लेने के बाद ऐप में स्टैम्प, फ़िल्टर या टिप्पणी बदली गई",
        // stamp editor
        "Your stamp" to "आपका स्टैम्प", "Show on the photo" to "फोटो पर क्या दिखे", "Full address" to "पूरा पता", "Coordinates" to "निर्देशांक", "Date and time" to "तारीख और समय", "GPS accuracy" to "GPS सटीकता",
        "Direction the camera faced" to "कैमरे की दिशा", "Air quality (US AQI)" to "वायु गुणवत्ता (US AQI)", "Plus code" to "प्लस कोड", "QR code that opens the location" to "लोकेशन खोलने वाला QR कोड",
        "On the Map card, Ticket and Register stamps" to "नक्शा कार्ड, टिकट और रजिस्टर स्टैम्प पर", "Wording" to "भाषा और लिखावट", "Language on the stamp" to "स्टैम्प की भाषा", "24-hour clock" to "24 घंटे की घड़ी",
        "Appearance" to "रूप", "Map picture" to "नक्शे का प्रकार", "Map distance" to "नक्शे की दूरी", "Town" to "कस्बा", "Area" to "इलाका", "Street" to "सड़क", "Building" to "इमारत", "Top" to "ऊपर", "Bottom" to "नीचे",
        "Stamp position" to "स्टैम्प की जगह", "Size" to "आकार", "Small" to "छोटा", "Normal" to "सामान्य", "Large" to "बड़ा", "Background strength" to "पृष्ठभूमि की गहराई", "Pin colour" to "पिन का रंग", "Your logo" to "आपका लोगो", "Choose a picture" to "तस्वीर चुनें", "Change picture" to "तस्वीर बदलें", "Remove" to "हटाएँ", "Chosen" to "चुना हुआ",
        // settings
        "App language" to "ऐप की भाषा", "Layout, language, map, logo" to "बनावट, भाषा, नक्शा, लोगो", "See if a photo was changed after it was taken" to "देखें कि फोटो बाद में बदली गई या नहीं", "Filing" to "फ़ोल्डर",
        "Gallery folders by" to "गैलरी में फ़ोल्डर किस हिसाब से", "Keep a clean copy" to "बिना स्टैम्प वाली कॉपी रखें", "Level line" to "सीध की रेखा", "The volume buttons also take a photo." to "वॉल्यूम बटन से भी फोटो ली जा सकती है।",
        "Saved places" to "सेव की गई जगहें", "Open Details on the camera to name the place you are at." to "जहाँ आप हैं उसे नाम देने के लिए कैमरे पर विवरण खोलें।", "About" to "ऐप के बारे में",
        "Photo size" to "फोटो का साइज़", "Small photos are quicker to send on slow internet." to "छोटी फोटो धीमे इंटरनेट पर जल्दी जाती हैं।", "Work to do every day" to "रोज़ का काम",
        // enums
        "Map card" to "नक्शा कार्ड", "Ticket" to "टिकट", "Big clock" to "बड़ी घड़ी", "Register" to "रजिस्टर", "Postmark" to "डाक मुहर", "Strip" to "पट्टी", "Minimal" to "सादा", "Satellite" to "सैटेलाइट",
        "Decimal" to "दशमलव", "Deg min sec" to "डिग्री मिनट", "Network time" to "नेटवर्क का समय", "Satellite time" to "सैटेलाइट का समय", "Phone clock" to "फ़ोन की घड़ी", "From the photo" to "फोटो से",
        "Place" to "जगह", "Place and work" to "जगह, काम", "Place and date" to "जगह, तारीख", "PDF report" to "PDF रिपोर्ट", "ZIP of photos" to "फोटो की ZIP", "Google Earth map" to "Google Earth नक्शा", "Excel sheet" to "Excel शीट",
        "Two photos a page with address, position and notes" to "हर पेज पर दो फोटो, पता और टिप्पणी के साथ", "Photos in folders by place" to "जगह के हिसाब से फ़ोल्डर में फोटो", "Every photo pinned where it was taken (KMZ)" to "हर फोटो नक्शे पर अपनी जगह (KMZ)", "One row a photo with all details (CSV)" to "हर फोटो की पूरी जानकारी एक लाइन में (CSV)",
        "Clear" to "साफ़", "Vivid" to "चटक", "Daylight" to "उजाला", "Dhoop" to "धूप", "Monsoon" to "बरसात", "Cool" to "ठंडा", "Fade" to "हल्का", "Film" to "फ़िल्म", "Mono" to "श्वेत-श्याम", "Noir" to "गहरा श्वेत-श्याम", "Document" to "दस्तावेज़",
        // messages and report
        "Export failed" to "फ़ाइल नहीं बनी", "Saved in Download/Phulwari" to "Download/Phulwari में सेव हुई", "Photo not saved" to "फोटो सेव नहीं हुई", "Not changed" to "बदलाव नहीं हुआ", "Making" to "बन रही है",
        "A PDF report can hold 100 photos. Select fewer." to "PDF रिपोर्ट में 100 फोटो तक आ सकती हैं। कम फोटो चुनें।", "None of these photos has a location" to "इनमें से किसी फोटो में लोकेशन नहीं है", "That picture could not be used" to "यह तस्वीर इस्तेमाल नहीं हो सकी",
        "No address found. Check your internet connection." to "पता नहीं मिला। इंटरनेट जाँचें।", "Address" to "पता", "Taken" to "समय", "Page" to "पेज", "Warning" to "ध्यान दें",
        "The phone was using a test (mock) location" to "फ़ोन में नकली लोकेशन चालू थी", "Imported photo, not taken in this app" to "गैलरी की फोटो, इस ऐप से नहीं ली गई", "Photo" to "फोटो", "Days" to "दिन", "Average present" to "औसत उपस्थिति", "Total" to "कुल",
        "Photo record made with the Phulwari app from the photos on this phone. It is not a government record." to "यह रिकॉर्ड फुलवारी ऐप ने इस फ़ोन की फोटो से बनाया है। यह सरकारी रिकॉर्ड नहीं है।",
    )
}

fun tr(en: String): String = if (Words.hi) Words.dict[en] ?: en else en
fun photosWord(n: Int): String = if (Words.hi) "$n फोटो" else if (n == 1) "1 photo" else "$n photos"
