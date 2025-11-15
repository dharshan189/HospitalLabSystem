import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpExchange;
import java.net.InetSocketAddress;
import java.util.*;
import java.io.*;
import java.text.SimpleDateFormat;

public class LabApp {

    static List<String[]> tokens = new ArrayList<>();

    static final String STAFF_USER = "dharshanss";
    static final String STAFF_PASS = "staff123";
    static final String DOCTOR_USER = "doctor1";
    static final String DOCTOR_PASS = "doc123";
    static final String UPLOAD_DIR = "uploads";


    static Map<String, String> patientCredentials = new HashMap<>();
    static Random rand = new Random();

    static final String PATIENT_FILE = "patients.txt";
    static int tokenCounter = 0;
    // Map patient ID -> list of report filenames (saved in UPLOAD_DIR)
    static Map<String, List<String>> patientReports = new HashMap<>();

    public static void main(String[] args) throws IOException, InterruptedException {
    loadPatients();
    savePatients();

    new File(UPLOAD_DIR).mkdirs(); // create uploads folder if not exists

    HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);

    server.createContext("/", new LoginHandler());
    server.createContext("/patient", new PatientHandler());
    server.createContext("/staff", new StaffHandler());
    server.createContext("/doctor", new DoctorHandler());

    // ✅ Add this new context here
    server.createContext("/uploads", exchange -> {
        String path = exchange.getRequestURI().getPath().replace("/uploads/", "");
        File file = new File(UPLOAD_DIR, path);
        if (!file.exists()) {
            exchange.sendResponseHeaders(404, -1);
            return;
        }
        byte[] bytes = java.nio.file.Files.readAllBytes(file.toPath());
        String contentType = java.nio.file.Files.probeContentType(file.toPath());
        if (contentType == null) contentType = "application/octet-stream";
        exchange.getResponseHeaders().add("Content-Type", contentType);
        // Let browser decide inline/display. PDFs will render in-browser if supported.
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    });

    server.setExecutor(null);
    server.start();
    System.out.println("✅ Server running at http://localhost:8080/");

    // Keep main thread alive so HttpServer threads keep running.
    // Previously the process exited immediately on some JVMs because
    // the HttpServer threads may not keep the JVM alive. Block here.
    new java.util.concurrent.CountDownLatch(1).await();
}


    // -------------------- LOAD / SAVE PATIENT FILE --------------------
    private static void loadPatients() {
        File file = new File(PATIENT_FILE);
        if (!file.exists()) return;

        try (BufferedReader br = new BufferedReader(new FileReader(file))) {
            String line;
            while ((line = br.readLine()) != null) {
                String[] parts = line.split(",");
                if (parts.length == 2) {
                    patientCredentials.put(parts[0], parts[1]);
                }
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static void savePatients() {
        File file = new File(PATIENT_FILE);
        try (BufferedWriter bw = new BufferedWriter(new FileWriter(file))) {
            for (Map.Entry<String, String> entry : patientCredentials.entrySet()) {
                bw.write(entry.getKey() + "," + entry.getValue());
                bw.newLine();
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    // -------------------- LOGIN HANDLER --------------------
    static class LoginHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            String query = exchange.getRequestURI().getQuery();

            // ---- NEW PATIENT REGISTRATION ----
            if (query != null && query.contains("newpatient=true")) {
                String newPid = generatePatientID();
                String newPass = generatePatientPassword(newPid);
                patientCredentials.put(newPid, newPass);
                savePatients();

                String response = "<html><head><title>New Patient Registered</title></head>"
                    + "<body style='font-family:Segoe UI; text-align:center; background:#e8f7e4;'>"
                    + "<h2>New Patient Registered Successfully!</h2>"
                    + "<h3>Your Patient ID: <b style='color:green;'>" + newPid + "</b></h3>"
                    + "<h3>Your Password: <b style='color:blue;'>" + newPass + "</b></h3>"
                    + "<p>Please note your credentials safely for future login.</p>"
                    + "<a href='/' style='display:inline-block; margin-top:20px; background:#333; color:white; "
                    + "padding:10px 20px; border-radius:6px; text-decoration:none;'>Back to Login</a>"
                    + "</body></html>";
                sendResponse(exchange, response);
                return;
            }

            // ---- LOGIN VALIDATION ----
            if (query != null) {
                // Patient Login
                if (query.contains("pid") && query.contains("ppass")) {
                    String[] params = query.split("&");
                    String pid = params[0].split("=")[1];
                    String ppass = params[1].split("=")[1];

                    if (patientCredentials.containsKey(pid) && patientCredentials.get(pid).equals(ppass)) {
                        exchange.getResponseHeaders().add("Location", "/patient?pid=" + pid);
                        exchange.sendResponseHeaders(302, -1);
                        return;
                    } else {
                        String response = "<script>alert('Invalid Patient ID or Password.');window.location.href='/';</script>";
                        sendResponse(exchange, response);
                        return;
                    }
                }

                // Staff Login
                else if (query.contains("uname") && query.contains("upass")) {
                    String[] params = query.split("&");
                    String uname = params[0].split("=")[1];
                    String upass = params[1].split("=")[1];

                    if (uname.equals(STAFF_USER) && upass.equals(STAFF_PASS)) {
                        exchange.getResponseHeaders().add("Location", "/staff");
                        exchange.sendResponseHeaders(302, -1);
                        return;
                    } else {
                        String response = "<script>alert('Invalid Staff Username or Password.');window.location.href='/';</script>";
                        sendResponse(exchange, response);
                        return;
                    }
                }

                // Doctor Login
                else if (query.contains("dname") && query.contains("dpass")) {
                    String[] params = query.split("&");
                    String dname = params[0].split("=")[1];
                    String dpass = params[1].split("=")[1];

                    if (dname.equals(DOCTOR_USER) && dpass.equals(DOCTOR_PASS)) {
                        exchange.getResponseHeaders().add("Location", "/doctor");
                        exchange.sendResponseHeaders(302, -1);
                        return;
                    } else {
                        String response = "<script>alert('Invalid Doctor Username or Password.');window.location.href='/';</script>";
                        sendResponse(exchange, response);
                        return;
                    }
                }
            }

            // ---- LOGIN PAGE HTML ----
            String html = """
            <html>
            <head>
            <title>Hospital Lab System - Login</title>
            <style>
            body {
                margin: 0; padding: 0;
                font-family: 'Segoe UI', sans-serif;
                background: url('https://media.istockphoto.com/id/860443522/video/close-up-shot-of-microscope.avif?s=640x640&k=20&c=RmH8njtbeaWImwiqUqRq6ygm-2_l03F_wAd5i_-2Vjc=') no-repeat center center fixed;
                background-size: cover;
                display: flex; flex-direction: column;
                align-items: center; justify-content: center;
                height: 100vh;
            }
            h2 { color: #2f3131; font-size: 32px; margin-bottom: 20px; }
            .tabs { display: flex; justify-content: center; margin-bottom: 20px; }
            .tab { padding: 10px 30px; cursor: pointer; background: #e0e0e0; margin: 0 5px;
                   border-radius: 10px 10px 0 0; font-weight: bold; }
            .tab.active { background: #ffffff; border-bottom: 2px solid #f2f7f0ff; }
            .form-box {
                background: rgba(255, 255, 255, 0.85);
                padding: 35px; border-radius: 15px;
                width: 380px; box-shadow: 0 6px 20px rgba(0,0,0,0.3);
                text-align: center;
            }
            input, button {
                width: 100%; padding: 10px; margin: 10px 0;
                border-radius: 6px; border: 1px solid #ccc;
            }
            button {
                background: #312f2fff; color: white;
                font-weight: bold; border: none; cursor: pointer;
            }
            button:hover { background: #444; }
            a { display: block; text-align: center; margin-top: 15px; color: #303133ff; }
            .hidden { display: none; }
            </style>
            </head>
            <body>

            <div class="tabs">
                <div class="tab active" onclick="showTab('patient')">Patient Login</div>
                <div class="tab" onclick="showTab('staff')">Staff Login</div>
                <div class="tab" onclick="showTab('doctor')">Doctor Login</div>
            </div>

            <div id="patient" class="form-box">
                <form method="get" action="/">
                    <label>Patient ID</label>
                    <input type="text" name="pid" maxlength="6" pattern="\\d{6}" 
                           oninput="this.value=this.value.replace(/[^0-9]/g,'')" 
                           required placeholder="Enter 6-digit Patient ID" title="Enter exactly 6 digits">
                    <label>Password</label>
                    <input type="password" name="ppass" required placeholder="Enter password">
                    <button type="submit">Login as Patient</button>
                    <a href="/?newpatient=true">New Patient? Register Here</a>
                </form>
            </div>

            <div id="staff" class="form-box hidden">
                <form method="get" action="/">
                    <label>Username</label>
                    <input type="text" name="uname" required placeholder="Enter staff username">
                    <label>Password</label>
                    <input type="password" name="upass" required placeholder="Enter password">
                    <button type="submit">Login as Staff</button>
                </form>
            </div>

            <div id="doctor" class="form-box hidden">
                <form method="get" action="/">
                    <label>Username</label>
                    <input type="text" name="dname" required placeholder="Enter doctor username">
                    <label>Password</label>
                    <input type="password" name="dpass" required placeholder="Enter password">
                    <button type="submit">Login as Doctor</button>
                </form>
            </div>

            <script>
            function showTab(tab) {
                ['patient','staff','doctor'].forEach(id => document.getElementById(id).classList.add('hidden'));
                document.getElementById(tab).classList.remove('hidden');
                document.querySelectorAll('.tab').forEach(t => t.classList.remove('active'));
                if(tab === 'patient') document.querySelectorAll('.tab')[0].classList.add('active');
                else if(tab === 'staff') document.querySelectorAll('.tab')[1].classList.add('active');
                else document.querySelectorAll('.tab')[2].classList.add('active');
            }
            </script>
            </body>
            </html>
            """;

            sendResponse(exchange, html);
        }
    }

// -------------------- PATIENT HANDLER --------------------
static class PatientHandler implements HttpHandler {
    // Map each test type to duration in minutes
    private static final Map<String,Integer> testDurationMins = new HashMap<>();
    // Map each test type to next available slot time
    private static final Map<String, java.time.LocalTime> nextSlotTime = new HashMap<>();
    // Map each test type to venue
    private static final Map<String,String> testVenues = new HashMap<>();
    // Map each test type to its own token counter
    private static final Map<String,Integer> testTypeCounters = new HashMap<>();

    static {
        // Initialize durations
        testDurationMins.put("Blood Test", 10);
        testDurationMins.put("Liver Function Test", 15);
        testDurationMins.put("ECG", 20);
        testDurationMins.put("MRI Scan", 30);
        // add more if needed

        // Initialize next slot times all starting at 9:00 AM
        java.time.LocalTime start = java.time.LocalTime.of(9,0);
        nextSlotTime.put("Blood Test", start);
        nextSlotTime.put("Liver Function Test", start);
        nextSlotTime.put("ECG", start);
        nextSlotTime.put("MRI Scan", start);
        // same for other tests

        // Initialize venues
        testVenues.put("Blood Test", "Blood Analysis Room - Lab 1");
        testVenues.put("Liver Function Test", "Biochemistry Room - Lab 2");
        testVenues.put("ECG", "Cardiology Unit - Lab 3");
        testVenues.put("MRI Scan", "Imaging Department - Lab 4");
        // add more venues if needed

        // Initialize counters
        testTypeCounters.put("Blood Test", 0);
        testTypeCounters.put("Liver Function Test", 0);
        testTypeCounters.put("ECG", 0);
        testTypeCounters.put("MRI Scan", 0);
        // add more for other test types
    }

    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();

        if (method.equalsIgnoreCase("GET")) {
            String query = exchange.getRequestURI().getQuery();
            String pid = "";
            if (query != null && query.contains("pid=")) {
                pid = query.split("pid=")[1];
                if (pid.contains("&")) pid = pid.split("&")[0];
            }

            // view reports page
            if (query != null && query.contains("viewreports=true")) {
                StringBuilder rh = new StringBuilder();
                rh.append("<html><head><title>Patient Reports</title>");
                rh.append("<style>"
                        + "body{font-family:'Segoe UI',sans-serif;background:#f4f7f6;padding:30px;}"
                        + "table{border-collapse:collapse;width:80%;margin:30px auto;}"
                        + "th,td{border:1px solid #ccc;padding:12px;text-align:center;}"
                        + "th{background:#2f3131;color:#fff;}"
                        + "tr:nth-child(even){background:#f8f8f8;}"
                        + "a.button{display:inline-block;margin:10px;padding:10px 20px;background:#2f3131;color:#fff;"
                        + "border-radius:6px;text-decoration:none;font-weight:bold;}"
                        + "a.button:hover{background:#444;}"
                        + "a.view{color:#004a99;text-decoration:none;font-weight:bold;}"
                        + "a.view:hover{text-decoration:underline;}"
                        + ".timestamp{color:#666;font-size:0.9em;}"
                        + "</style>");
                rh.append("</head><body>");
                rh.append("<div style='text-align:center;'>");
                rh.append("<a href='/patient?pid=" + pid + "' class='button'>Back to Patient Page</a>");
                rh.append("<h2>My Lab Reports</h2>");
                rh.append("<p style='color:#666;'>Patient ID: " + pid + "</p>");
                rh.append("</div>");

                List<String> reps = patientReports.get(pid);
                if (reps == null || reps.isEmpty()) {
                    rh.append("<p style='text-align:center;margin:40px;'>No reports have been uploaded yet.</p>");
                } else {
                    rh.append("<table>");
                    rh.append("<tr><th>#</th><th>Report File</th><th>Upload Date & Time</th><th>Actions</th></tr>");
                    int idx = 1;
                    SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy hh:mm a");
                    for (String fname : reps) {
                        String uploadedAt = "Unknown";
                        try {
                            String prefix = pid + "_report_";
                            if (fname.startsWith(prefix)) {
                                String rest = fname.substring(prefix.length());
                                int ix = rest.indexOf('_');
                                if (ix > 0) {
                                    String ts = rest.substring(0, ix);
                                    long t = Long.parseLong(ts);
                                    uploadedAt = sdf.format(new java.util.Date(t));
                                }
                            }
                        } catch (Exception ex) {
                        }
                        rh.append("<tr>");
                        rh.append("<td>").append(idx++).append("</td>");
                        rh.append("<td>").append(fname.substring(fname.lastIndexOf('_') + 1)).append("</td>");
                        rh.append("<td class='timestamp'>").append(uploadedAt).append("</td>");
                        rh.append("<td>")
                          .append("<a href='/uploads/").append(fname).append("' target='_blank' class='view'>View</a>")
                          .append(" | ")
                          .append("<a href='/uploads/").append(fname).append("' download class='view'>Download</a>")
                          .append("</td>");
                        rh.append("</tr>");
                    }
                    rh.append("</table>");
                }

                rh.append("</body></html>");
                sendResponse(exchange, rh.toString());
                return;
            }

           // token application form
String html = "<html><head><title>Patient - Apply Token</title>"
        + "<style>"
        + "body { font-family:'Segoe UI',sans-serif; background:#97f194ff; display:flex; justify-content:center; align-items:center; min-height:100vh;}"
        + ".form-box { background:#a1cfddff; padding:40px; border-radius:12px; width:500px; box-shadow:0 8px 20px rgba(0,0,0,0.2); position:relative;}"
        + "h2 {text-align:center;}"
        + "label {font-weight:bold;}"
        + "input, select, button { width:100%; padding:12px; margin:10px 0; border-radius:6px; border:1px solid #ccc;}"
        + "button { background:#2f3131ff; color:white; border:none; cursor:pointer; font-weight:bold;}"
        + "button:hover { background:#555;}"
        + ".view-reports, .logout { position:absolute; top:10px; background:#2f3131ff; color:white; "
        + "text-decoration:none; padding:8px 15px; border-radius:4px; font-size:14px;}"
        + ".view-reports:hover, .logout:hover { background:#444;}"
        + ".view-reports { right:120px; }"
        + ".logout { right:10px; }"
        + "</style></head><body>"
        + "<div class='form-box'>"

        // View Reports button
        + "<a href='/patient?pid=" + pid + "&viewreports=true' class='view-reports'>View Reports</a>"

        // NEW: Logout button added
        + "<a href='/' class='logout'>Logout</a>"

        + "<h2>Apply for Lab Token</h2>"
        + "<form method='post' action='/patient' enctype='multipart/form-data'>"
        + "<input type='hidden' name='pid' value='" + pid + "'>"
        + "<label>Name of the Patient</label>"
        + "<input type='text' name='name' required oninput=\"this.value=this.value.replace(/[^a-zA-Z\\s]/g,'')\" placeholder='Enter patient name'>"
        + "<label>Test Type</label>"
        + "<select name='test' required>"
        + "<option value='' disabled selected>Select Test</option>"
        + "<option>Blood Test</option><option>Liver Function Test</option><option>ECG</option><option>MRI Scan</option></select>"
        + "<label>Mobile No</label>"
        + "<input type='text' name='mobile' maxlength='10' required placeholder='Enter 10-digit mobile number' "
        + "pattern='[6-9][0-9]{9}' title='Enter valid 10-digit number'>"
        + "<label>Blood Group</label>"
        + "<select name='blood' required>"
        + "<option value='' disabled selected>Select Blood Group</option>"
        + "<option>A+</option><option>B+</option><option>O+</option><option>AB+</option>"
        + "<option>A-</option><option>B-</option><option>O-</option><option>AB-</option></select>"
        + "<label>Place</label>"
        + "<input type='text' name='place' required oninput=\"this.value=this.value.replace(/[^a-zA-Z\\s]/g,'')\" placeholder='Enter place'>"
        + "<label>Prescription (Image)</label>"
        + "<input type='file' name='prescription' accept='image/*' required>"
        + "<button type='submit'>Apply</button>"
        + "</form></div></body></html>";


       
                    

            sendResponse(exchange, html);
            return;
        }

        // POST (apply token)
        if (method.equalsIgnoreCase("POST")) {
            String contentType = exchange.getRequestHeaders().getFirst("Content-type");
            if (contentType == null || !contentType.contains("boundary=")) {
                sendResponse(exchange, "Invalid form submission");
                return;
            }
            String boundary = "--" + contentType.split("boundary=")[1];
            InputStream input = exchange.getRequestBody();
            byte[] data = input.readAllBytes();
            String body = new String(data, "ISO-8859-1");

            Map<String,String> fields = new HashMap<>();
            String presFilename = null;

            for (String part : body.split(boundary)) {
                if (part.contains("Content-Disposition")) {
                    String name = part.split("name=\"")[1].split("\"")[0];
                    if (part.contains("filename=\"")) {
                        String filename = part.split("filename=\"")[1].split("\"")[0];
                        int start = part.indexOf("\r\n\r\n")+4;
                        int end   = part.lastIndexOf("\r\n");
                        byte[] fileBytes = Arrays.copyOfRange(data, body.indexOf(part)+start, body.indexOf(part)+end);
                        File file = new File(UPLOAD_DIR, filename);
                        try (FileOutputStream fos = new FileOutputStream(file)) {
                            fos.write(fileBytes);
                        }
                        presFilename = filename;
                        fields.put("prescription", filename);
                    } else {
                        int start = part.indexOf("\r\n\r\n")+4;
                        int end   = part.lastIndexOf("\r\n");
                        if (start>0 && end>start) {
                            fields.put(name, part.substring(start, end).trim());
                        }
                    }
                }
            }

            String pid   = fields.get("pid");
            String name  = fields.get("name");
            String test  = fields.get("test");
            String mobile= fields.get("mobile");
            String place = fields.get("place");
            String blood = fields.get("blood");
            String pres  = presFilename;

            // **New token number logic**
            int count = testTypeCounters.getOrDefault(test, 0) + 1;
            testTypeCounters.put(test, count);
            String code = test.replaceAll("\\s+","_").toUpperCase();
            String tokenNumber = code + "-" + String.format("%02d", count);

            // scheduling logic
            int duration = testDurationMins.getOrDefault(test, 15);
            java.time.LocalTime slot = nextSlotTime.getOrDefault(test, java.time.LocalTime.of(9,0));
            java.time.LocalTime closing = java.time.LocalTime.of(19,0);

            if (slot.isAfter(closing) || slot.equals(closing)) {
                String alert = "<script>alert('Lab time is over — no token slots available for " + test + "');"
                             + "window.location='/patient?pid=" + pid + "';</script>";
                sendResponse(exchange, alert);
                return;
            }

            String venue = testVenues.getOrDefault(test, "General Diagnostics Lab");
            String scheduledTime = slot.format(java.time.format.DateTimeFormatter.ofPattern("hh:mm a"));

            // update next slot for this test type
            nextSlotTime.put(test, slot.plusMinutes(duration));

            // store token data
            tokens.add(new String[] {
                tokenNumber,
                pid,
                name,
                test,
                venue,
                scheduledTime,
                mobile,
                place,
                blood,
                pres
            });
            System.out.println("DEBUG: token applied -> " + Arrays.toString(tokens.get(tokens.size()-1)));

     String success = "<html><body style='font-family:Segoe UI;text-align:center;background:#e8f7e4;'>"
       + "<h2>Token Applied Successfully</h2>"
       + "<h3>Token Number: " + tokenNumber + "</h3>"
       + "<h3>Venue: " + venue + "</h3>"
       + "<h3>Scheduled Time: " + scheduledTime + "</h3>"
       + "<h3><img src='/uploads/" + pres + "' width='150'></h3>"
       + "<a href='/patient?pid=" + pid + "'>Back to Patient Page</a>"
       + "<br><br>"

      
       + "<a href='/' style='display:inline-block;padding:10px 20px;"
       + "background:black;color:white;text-decoration:none;"
       + "border-radius:6px;font-weight:bold;'>Logout</a>"

       + "</body></html>";


sendResponse(exchange, success);
        }
    }
    private static void sendResponse(HttpExchange exchange, String response) throws IOException {
        byte[] bytes = response.getBytes("UTF-8");
        exchange.getResponseHeaders().add("Content-Type", "text/html; charset=UTF-8");
        exchange.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }
}

// -------------------- STAFF HANDLER --------------------
static class StaffHandler implements HttpHandler {

    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();

        // ------------------- FILE UPLOAD (POST) -------------------
        if (method.equalsIgnoreCase("POST")) {

            String contentType = exchange.getRequestHeaders().getFirst("Content-type");
            if (contentType == null || !contentType.contains("boundary=")) {
                sendResponse(exchange, "Invalid form submission");
                return;
            }

            String boundary = "--" + contentType.split("boundary=")[1];
            InputStream input = exchange.getRequestBody();
            byte[] data = input.readAllBytes();
            String body = new String(data, "ISO-8859-1");

            String pid = null;
            byte[] fileBytes = null;
            String originalFilename = null;

            // Parse multipart
            String[] parts = body.split(boundary);
            for (String part : parts) {
                if (!part.contains("Content-Disposition")) continue;

                if (part.contains("name=\"pid\"")) {
                    int s = part.indexOf("\r\n\r\n") + 4;
                    int e = part.lastIndexOf("\r\n");
                    pid = part.substring(s, e).trim().toLowerCase();
                }

                if (part.contains("name=\"file\"") && part.contains("filename=")) {
                    String[] contentDisp = part.split("\\r?\\n")[1].split(";");
                    for (String cd : contentDisp) {
                        if (cd.trim().startsWith("filename=")) {
                            originalFilename =
                                cd.substring(cd.indexOf("=") + 2, cd.length() - 1);
                        }
                    }

                    if (originalFilename != null && !originalFilename.isEmpty()) {
                        int s = part.indexOf("\r\n\r\n") + 4;
                        int e = part.lastIndexOf("\r\n");
                        fileBytes = Arrays.copyOfRange(data,
                                body.indexOf(part) + s,
                                body.indexOf(part) + e);
                    }
                }
            }

            if (pid == null || pid.isEmpty()) {
                sendResponse(exchange,
                        "<script>alert('Enter Patient ID');window.history.back();</script>");
                return;
            }
            if (fileBytes == null) {
                sendResponse(exchange,
                        "<script>alert('Select file');window.history.back();</script>");
                return;
            }

            // Save file
            String timestamp = String.valueOf(System.currentTimeMillis());
            String savedFileName = pid + "_report_" + timestamp + "_" + originalFilename;

            File uploadDir = new File(UPLOAD_DIR);
            if (!uploadDir.exists()) uploadDir.mkdirs();

            File file = new File(uploadDir, savedFileName);
            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(fileBytes);

                patientReports.computeIfAbsent(pid, k -> new ArrayList<>())
                        .add(savedFileName);

                System.out.println("Saved Report: " + savedFileName);
            }

            // Success page
            String resp =
                "<html><body style='font-family:Segoe UI;text-align:center;background:#e8f7e4;'>"
                + "<h2>Report Uploaded Successfully for Patient ID: " + pid + "</h2>"
                + "<a href='/staff' style='margin-top:10px;display:inline-block;'>Back</a>"
                + "</body></html>";

            sendResponse(exchange, resp);
            return;
        }

        // ------------------- STAFF PAGE (GET) -------------------
        String query = exchange.getRequestURI().getQuery();
        boolean showUploadForm = query != null && query.contains("upload=true");

        String searchPid = null;
        if (query != null && query.contains("search=")) {
            searchPid = query.split("search=")[1];
        }

        // 🔥 FIX: Prevent crash when search box is empty
        if (searchPid != null && searchPid.trim().isEmpty()) {
            searchPid = null;
        }

        StringBuilder html = new StringBuilder();

        html.append("<html><head><title>Staff Panel</title>");
        html.append("<meta http-equiv='refresh' content='5'>"); 

        html.append("<style>");
        html.append("body {font-family:Segoe UI;background:#fafaf8;padding:40px;}");
        html.append("table {border-collapse:collapse;width:95%;margin:auto;font-size:15px;}");
        html.append("th,td {border:1px solid #ccc;padding:10px;text-align:center;vertical-align:middle;}");
        html.append("th {background:#2f3131;color:white;}");
        html.append(".btn {padding:10px 18px;border-radius:6px;text-decoration:none;color:white;display:inline-block;}");
        html.append("</style></head><body>");

        // Upload button (left)
        html.append("<a href='/staff?upload=true' class='btn' "
                + "style='background:#004a99;margin-right:10px;'>Upload Report</a>");

        // Logout (right)
        html.append("<form action='/' method='get' style='float:right;margin-top:0;'>");
        html.append("<button type='submit' class='btn' style='background:black;'>Logout</button>");
        html.append("</form>");

        // ---------------- UPLOAD FORM ----------------
        if (showUploadForm) {
            html.append("<div style='max-width:600px;margin:80px auto;background:#fff;"
                    + "padding:20px;border-radius:10px;background:#f4f7f6;box-shadow:0 6px 20px rgba(0,0,0,0.2);'>");
            html.append("<h2>Upload Report</h2>");
            html.append("<form method='post' action='/staff' enctype='multipart/form-data'>");
            html.append("Patient ID:<input type='text' name='pid' required style='width:100%;padding:8px;margin-top:8px;'><br><br>");
            html.append("File:<input type='file' name='file' required style='width:100%;padding:8px;margin-top:8px;'><br><br>");
            html.append("<button type='submit' class='btn' style='background:#2f3131;'>Upload</button>");
            html.append("</form></div>");
            html.append("</body></html>");
            sendResponse(exchange, html.toString());
            return;
        }

        // ---------------- SEARCH BAR ----------------
        html.append("<h2 style='text-align:center;margin-top:10px;'>Applied Tokens</h2>");

        html.append("<form method='get' action='/staff' "
                + "style='text-align:center;margin-bottom:20px;margin-top:10px;'>");

        html.append("<input type='text' maxlength='6' name='search' "
                + "placeholder='Enter 6-digit Patient ID' "
                + "style='width:300px;border-radius:6px;padding:10px;'>");

        html.append("<button type='submit' class='btn' "
                + "style='background:#2f3131;margin-left:8px;'>Search</button>");

        html.append("</form>");

        // ---------------- FILTER DATA ----------------
        List<String[]> filtered = new ArrayList<>();

        if (searchPid == null) {
            filtered = tokens;
        } else {
            for (String[] t : tokens) {
                if (t[1].equalsIgnoreCase(searchPid)) {
                    filtered.add(t);
                }
            }
        }

        // ---------------- SHOW TABLE ----------------
        if (filtered.isEmpty()) {
            html.append("<p style='text-align:center;color:red;'>No patient found.</p>");
        } else {

            html.append("<table><tr>"
                    + "<th>Token No</th>"
                    + "<th>Patient ID</th>"
                    + "<th>Name</th>"
                    + "<th>Test</th>"
                    + "<th>Mobile</th>"
                    + "<th>Place</th>"
                    + "<th>Blood Group</th>"
                    + "<th>Prescription</th>"
                    + "<th>Time</th>"
                    + "<th>Venue</th>"
                    + "</tr>");

            for (String[] t : filtered) {

                html.append("<tr>");

                html.append("<td>").append(escapeHtml(t[0])).append("</td>");
                html.append("<td>").append(escapeHtml(t[1])).append("</td>");
                html.append("<td>").append(escapeHtml(t[2])).append("</td>");
                html.append("<td>").append(escapeHtml(t[3])).append("</td>");
                html.append("<td>").append(escapeHtml(t[6])).append("</td>");
                html.append("<td>").append(escapeHtml(t[7])).append("</td>");
                html.append("<td>").append(escapeHtml(t[8])).append("</td>");

                String f = t[9];
                if (f != null && !f.isEmpty()) {

                    String encoded = java.net.URLEncoder.encode(f, "UTF-8").replace("+", "%20");

                    html.append("<td><a href='/uploads/")
                        .append(encoded)
                        .append("' target='_blank' style='text-decoration:none;'>")
                        .append("<img src='/uploads/")
                        .append(encoded)
                        .append("' width='100' style='border-radius:6px;border:1px solid #333;'>")
                        .append("</a></td>");
                } else {
                    html.append("<td>No Image</td>");
                }

                html.append("<td>").append(escapeHtml(t[5])).append("</td>");
                html.append("<td>").append(escapeHtml(t[4])).append("</td>");

                html.append("</tr>");
            }

            html.append("</table>");
        }

        html.append("</body></html>");
        sendResponse(exchange, html.toString());
    }

    // small helper to avoid breaking HTML
    private String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}






// -------------------- DOCTOR HANDLER --------------------

static class DoctorHandler implements HttpHandler {
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod();

        if (method.equalsIgnoreCase("GET")) {
            StringBuilder html = new StringBuilder();
            html.append("<html><head><title>Doctor Dashboard</title>");
            html.append("<style>"
                    + "body{font-family:'Segoe UI',sans-serif;background:#e8f4f8;padding:30px;}"
                    + "table{border-collapse:collapse;width:90%;margin:30px auto;}"
                    + "th,td{border:1px solid #ccc;padding:12px;text-align:center;}"
                    + "th{background:#2f3131;color:#fff;}"
                    + "tr:nth-child(even){background:#f8f8f8;}"
                    + "a.button{display:inline-block;margin:10px;padding:10px 20px;background:#2f3131;color:#fff;"
                    + "border-radius:6px;text-decoration:none;font-weight:bold;}"
                    + "a.button:hover{background:#444;}"
                    + "a.view{color:#004a99;text-decoration:none;font-weight:bold;}"
                    + "a.view:hover{text-decoration:underline;}"
                    + ".timestamp{color:#666;font-size:0.9em;}"
                    + "</style></head><body>");
            html.append("<div style='text-align:center;'>");
            html.append("<a href='/' class='button'>Logout</a>");
            html.append("<h2>Doctor - View All Uploaded Reports</h2>");
            html.append("</div>");

            if (patientReports.isEmpty()) {
                html.append("<p style='text-align:center;margin:40px;'>No reports have been uploaded yet.</p>");
            } else {
                html.append("<table>");
                html.append("<tr><th>#</th><th>Patient ID</th><th>Report File</th><th>Upload Date & Time</th><th>Actions</th></tr>");
                int idx = 1;
                SimpleDateFormat sdf = new SimpleDateFormat("dd MMM yyyy hh:mm a");

                for (Map.Entry<String, List<String>> entry : patientReports.entrySet()) {
                    String pid = entry.getKey();
                    List<String> files = entry.getValue();

                    for (String fname : files) {
                        String uploadedAt = "Unknown";
                        try {
                            String prefix = pid + "_report_";
                            if (fname.startsWith(prefix)) {
                                String rest = fname.substring(prefix.length());
                                int ix = rest.indexOf('_');
                                if (ix > 0) {
                                    String ts = rest.substring(0, ix);
                                    long t = Long.parseLong(ts);
                                    uploadedAt = sdf.format(new java.util.Date(t));
                                }
                            }
                        } catch (Exception ex) {
                            // ignore parse errors
                        }

                        html.append("<tr>");
                        html.append("<td>").append(idx++).append("</td>");
                        html.append("<td>").append(pid).append("</td>");
                        html.append("<td>").append(fname.substring(fname.lastIndexOf('_') + 1)).append("</td>");
                        html.append("<td class='timestamp'>").append(uploadedAt).append("</td>");
                        html.append("<td>")
                            .append("<a href='/uploads/").append(fname).append("' target='_blank' class='view'>View</a>")
                            .append(" | ")
                            .append("<a href='/uploads/").append(fname).append("' download class='view'>Download</a>")
                            .append("</td>");
                        html.append("</tr>");
                    }
                }
                html.append("</table>");
            }

            html.append("</body></html>");
            sendResponse(exchange, html.toString());
        }
    }
}




    // -------------------- HELPER METHODS --------------------
    private static void sendResponse(HttpExchange exchange, String response) throws IOException {
        exchange.sendResponseHeaders(200, response.getBytes().length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(response.getBytes());
        }
    }

    private static String generatePatientID() {
        int pid;
        do {
            pid = 100000 + rand.nextInt(900000);
        } while (patientCredentials.containsKey(String.valueOf(pid)));
        return String.valueOf(pid);
    }

    private static String generatePatientPassword(String pid) {
        return "patient@" + pid;
    }
}
