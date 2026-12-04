package hospitalqueueproject;




import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.RoundRectangle2D;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedList;
import java.util.PriorityQueue;
import java.util.Queue;
import java.util.Comparator;
import java.util.List;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

    /**
     * Hospital Queue Management System - full Swing GUI (v4)
     * ---------------------------------------------------------
     * Modules: Dashboard, Register Patient, Emergency Patient, Queue Management,
     * Emergency Queue, Patient Details, Doctor Management, Reports,
     * Patient History, Settings.
     *
     * Core data structures:
     * - regularQueue : Queue<Patient> (FIFO - LinkedList)
     * - emergencyQueue : PriorityQueue<Patient> (ordered by emergency level)
     */
    public class HospitalQueueGUI extends JFrame {

        // ---------- Palette ----------
        private static final Color SIDEBAR_BG = new Color(0x14213D);
        private static final Color SIDEBAR_ACTIVE = new Color(0x1D9E75);
        private static final Color SIDEBAR_HOVER = new Color(0x223259);
        private static final Color ACCENT = new Color(0x1D9E75);
        private static final Color ACCENT_DARK = new Color(0x167A5C);
        private static final Color DANGER = new Color(0xD8503A);
        private static final Color DANGER_BG = new Color(0xFCEDEA);
        private static final Color TEXT_MAIN = new Color(0x1E2A32);
        private static final Color TEXT_MUTED = new Color(0x8A94A6);
        private static final Color BORDER = new Color(0xE4E9E8);
        private Color bgColor = new Color(0xEFF3F2);
        private Color cardColor = Color.WHITE;

        private static final Font FONT_LOGO = new Font("SansSerif", Font.BOLD, 18);
        private static final Font FONT_TITLE = new Font("SansSerif", Font.BOLD, 22);
        private static final Font FONT_LABEL = new Font("SansSerif", Font.PLAIN, 13);
        private static final Font FONT_BOLD = new Font("SansSerif", Font.BOLD, 15);
        private static final Font FONT_STAT = new Font("SansSerif", Font.BOLD, 24);
        private static final Font FONT_NAV = new Font("SansSerif", Font.PLAIN, 13);

        private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("dd-MM-yyyy HH:mm");

        // ---------- Data structures ----------
        private final Queue<Patient> regularQueue = new LinkedList<>();
        private final PriorityQueue<Patient> emergencyQueue = new PriorityQueue<>(
                Comparator.comparingInt(p -> severityRank(p.emergencyLevel)));
        private final List<Patient> allPatients = new ArrayList<>(); // full history
        private final List<Doctor> doctors = new ArrayList<>();
        private int totalServedToday = 0;
        private final List<Long> waitTimes = new ArrayList<>();
        private int regularCounter = 0;
        private int emergencyCounter = 0;
        private int doctorCounter = 0;


        private String hospitalName = "City Care Hospital";
        private String receptionistName = "Receptionist";
        private boolean darkMode = false;
        // ML: Naive Bayes classifier for symptom-based department prediction
        private final SymptomClassifier symptomClassifier = new SymptomClassifier();

        // ---------- Navigation ----------
        private String currentlyServingToken = "None yet";
        private StatusServer statusServer;
        private CardLayout cardLayout;
        private JPanel cardsContainer;
        private JPanel contentWrapper;
        private final Map<String, RoundedPanel> navButtons = new LinkedHashMap<>();
        private String activeView = "Dashboard";

        // ---------- Dashboard labels ----------
        private JLabel dashTotalReg, dashWaiting, dashEmergency, dashServedToday, dashDoctorsAvail;

        // ---------- Register Patient form ----------
        private JLabel regTokenPreview, regDateTime;
        private JTextField regName, regAge, regPhone, regDisease;
        private JComboBox<String> regGender, regDoctor;

        // ---------- Emergency Patient form ----------
        private JLabel emgTokenPreview, emgDateTime;
        private JTextField emgName, emgAge, emgPhone, emgDisease;
        private JComboBox<String> emgGender, emgDoctor, emgLevel;

        // ---------- Queue management table ----------
        private DefaultTableModel queueTableModel;
        private JTable queueTable;

        // ---------- Emergency queue table ----------
        private DefaultTableModel emergencyTableModel;
        private JTable emergencyTable;

        // ---------- Patient details ----------
        private JTextField searchField;
        private JComboBox<String> searchType;
        private JTextArea searchResultArea;

        // ---------- Doctor management ----------
        private DefaultTableModel doctorTableModel;
        private JTable doctorTable;
        private JTextField docNameField, docDeptField;
        private JComboBox<String> docAvailField;
        private int selectedDoctorIndex = -1;

        // ---------- Reports ----------
        private JLabel repPatientsToday, repEmergencyCases, repAvgWait, repTotalServed;

        // ---------- Patient history ----------
        private DefaultTableModel historyTableModel;

        // ---------- Settings ----------
        private JTextField hospitalNameField, receptionistNameField;

        public HospitalQueueGUI() {
            Database.initialize();
            setTitle("Hospital Queue Management System");
            setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            setSize(1250, 760);
            setLocationRelativeTo(null);
            setLayout(new BorderLayout());

            add(buildSidebar(), BorderLayout.WEST);

            cardLayout = new CardLayout();
            cardsContainer = new JPanel(cardLayout);
            cardsContainer.setOpaque(false);

            cardsContainer.add(buildDashboardView(), "Dashboard");
            cardsContainer.add(buildRegisterPatientView(), "Register Patient");
            cardsContainer.add(buildEmergencyPatientView(), "Emergency Patient");
            cardsContainer.add(buildQueueManagementView(), "Queue Management");
            cardsContainer.add(buildEmergencyQueueView(), "Emergency Queue");
            cardsContainer.add(buildPatientDetailsView(), "Patient Details");
            cardsContainer.add(buildDoctorManagementView(), "Doctor Management");
            cardsContainer.add(buildReportsView(), "Reports");
            cardsContainer.add(buildPatientHistoryView(), "Patient History");
            cardsContainer.add(buildSettingsView(), "Settings");

            contentWrapper = new JPanel(new BorderLayout());
            contentWrapper.setBackground(bgColor);
            contentWrapper.setBorder(new EmptyBorder(20, 24, 20, 24));
            contentWrapper.add(cardsContainer, BorderLayout.CENTER);
            add(contentWrapper, BorderLayout.CENTER);

            seedSampleDoctors();
            try {
                statusServer = new StatusServer(this, 8085);
                statusServer.start();
            } catch (java.io.IOException ex) {
                System.err.println("Could not start status server: " + ex.getMessage());
            }
            trainSymptomClassifier();

            loadSavedTrainingExamples();   // NEW LINE
            loadPatientsFromDatabase();
            refreshAll();

        }

        private void seedSampleDoctors() {
            if (Database.countDoctors() > 0) {
                doctors.addAll(Database.loadDoctors());
                for (Doctor d : doctors) {
                    doctorCounter = Math.max(doctorCounter, parseTokenNumber(d.id));
                }
                return;
            }



            doctors.add(new Doctor(nextDoctorId(), "Dr. Sharma", "General Medicine", "Available"));
            doctors.add(new Doctor(nextDoctorId(), "Dr. Mohan", "General Medicine", "Available"));
            doctors.add(new Doctor(nextDoctorId(), "Dr. Krishna", "General Medicine", "Available"));
            doctors.add(new Doctor(nextDoctorId(), "Dr. Singh", "Orthopedics", "Available"));
            doctors.add(new Doctor(nextDoctorId(), "Dr. Mehta", "Cardiology", "Unavailable"));
            doctors.add(new Doctor(nextDoctorId(), "Dr. Kapoor", "Ophthalmology", "Available"));
            doctors.add(new Doctor(nextDoctorId(), "Dr. Nair", "ENT", "Available"));
            doctors.add(new Doctor(nextDoctorId(), "Dr. Khan", "Dermatology", "Available"));
            doctors.add(new Doctor(nextDoctorId(), "Dr. Gupta", "Neurology", "Available"));
            doctors.add(new Doctor(nextDoctorId(), "Dr. Reddy", "Gynecology", "Available"));
            doctors.add(new Doctor(nextDoctorId(), "Dr. Iyer", "Pediatrics", "Available"));
            doctors.add(new Doctor(nextDoctorId(), "Dr. Verma", "Psychiatry", "Available"));
            doctors.add(new Doctor(nextDoctorId(), "Dr. Bhatt", "Urology", "Available"));
            doctors.add(new Doctor(nextDoctorId(), "Dr. Joshi", "Dentistry", "Available"));
            doctors.add(new Doctor(nextDoctorId(), "Dr. Pillai", "Pulmonology", "Available"));
            doctors.add(new Doctor(nextDoctorId(), "Dr. Rao", "Gastroenterology", "Available"));
            doctors.add(new Doctor(nextDoctorId(), "Dr. Das", "Endocrinology", "Available"));
        }
        private void trainSymptomClassifier() {
            symptomClassifier.train("fracture broken bone leg arm fall injury swelling joint pain", "Orthopedics");
            symptomClassifier.train("back pain knee pain joint stiffness arthritis sprain", "Orthopedics");
            symptomClassifier.train("chest pain heart palpitations breathlessness high blood pressure", "Cardiology");
            symptomClassifier.train("irregular heartbeat chest tightness dizziness cardiac", "Cardiology");
            symptomClassifier.train("fever cold cough headache body ache weakness flu", "General Medicine");
            symptomClassifier.train("stomach pain nausea vomiting diarrhea indigestion infection", "General Medicine");
            symptomClassifier.train("sore throat runny nose fatigue mild fever", "General Medicine");
            symptomClassifier.train("eye pain blurred vision redness itching burning eyes", "Ophthalmology");
            symptomClassifier.train("vision problem watery eyes swelling eyelid cataract glasses", "Ophthalmology");
//            symptomClassifier.train("fever cold cough headache body ache weakness flu chills", "General Medicine");
//            symptomClassifier.train("stomach pain nausea vomiting diarrhea indigestion infection", "General Medicine");
//            symptomClassifier.train("sore throat runny nose fatigue mild fever tiredness", "General Medicine");
            symptomClassifier.train("general checkup weakness dehydration viral infection typhoid", "General Medicine");
            // Pulmonology — asthma ke liye aur strong examples
            symptomClassifier.train("breathing difficulty asthma wheezing chronic cough lung", "Pulmonology");
            symptomClassifier.train("chest congestion pneumonia bronchitis tuberculosis", "Pulmonology");
            symptomClassifier.train("asthma attack inhaler breathlessness wheeze allergy cough", "Pulmonology");
            symptomClassifier.train("shortness of breath lung infection respiratory problem", "Pulmonology");

// Endocrinology — diabetes ke liye aur strong examples
            symptomClassifier.train("diabetes thyroid weight gain hormone imbalance", "Endocrinology");
            symptomClassifier.train("excessive thirst frequent urination fatigue blood sugar", "Endocrinology");
            symptomClassifier.train("diabetic high sugar level insulin glucose imbalance", "Endocrinology");
            symptomClassifier.train("thyroid problem weight loss hormonal disorder metabolism", "Endocrinology");

            // Orthopedics
            symptomClassifier.train("fracture broken bone leg arm fall injury swelling joint pain", "Orthopedics");
            symptomClassifier.train("back pain knee pain joint stiffness arthritis sprain", "Orthopedics");
            symptomClassifier.train("shoulder pain neck pain spine muscle strain ligament tear", "Orthopedics");
            symptomClassifier.train("hip pain bone fracture accident injury limping", "Orthopedics");

            // Cardiology
            symptomClassifier.train("chest pain heart palpitations breathlessness high blood pressure", "Cardiology");
            symptomClassifier.train("irregular heartbeat chest tightness dizziness cardiac", "Cardiology");
            symptomClassifier.train("heart attack blood pressure cholesterol chest discomfort", "Cardiology");
            symptomClassifier.train("shortness of breath fatigue swelling legs heart failure", "Cardiology");

            // Ophthalmology
            symptomClassifier.train("eye pain blurred vision redness itching burning eyes", "Ophthalmology");
            symptomClassifier.train("vision problem watery eyes swelling eyelid cataract glasses", "Ophthalmology");
            symptomClassifier.train("eye infection conjunctivitis dry eyes vision loss", "Ophthalmology");

            // ENT (Ear, Nose, Throat)
            symptomClassifier.train("ear pain hearing loss ear infection tinnitus ringing ears", "ENT");
            symptomClassifier.train("nose block sinus congestion nasal bleeding smell loss", "ENT");
            symptomClassifier.train("throat pain tonsils voice loss swallowing difficulty", "ENT");

            // Dermatology
            symptomClassifier.train("skin rash itching allergy redness acne pimples", "Dermatology");
            symptomClassifier.train("skin infection eczema psoriasis hair fall dandruff", "Dermatology");
            symptomClassifier.train("skin allergy fungal infection mole spots pigmentation", "Dermatology");

            // Neurology
            symptomClassifier.train("headache migraine seizure numbness tingling weakness", "Neurology");
            symptomClassifier.train("memory loss confusion dizziness fainting tremor", "Neurology");
            symptomClassifier.train("paralysis stroke nerve pain epilepsy balance problem", "Neurology");

            // Gynecology
            symptomClassifier.train("pregnancy menstrual pain irregular periods pelvic pain", "Gynecology");
            symptomClassifier.train("women health checkup ovarian cyst pregnancy checkup", "Gynecology");

            // Pediatrics
            symptomClassifier.train("child fever vomiting diarrhea vaccination newborn baby", "Pediatrics");
            symptomClassifier.train("infant cough cold child growth development checkup", "Pediatrics");

            // Psychiatry
            symptomClassifier.train("anxiety depression stress insomnia sleep disorder panic", "Psychiatry");
            symptomClassifier.train("mental health mood swings behavior problem trauma", "Psychiatry");

            // Urology
            symptomClassifier.train("urine infection kidney stone urinary pain frequent urination", "Urology");
            symptomClassifier.train("bladder problem prostate pain blood in urine", "Urology");

            // Dentistry
            symptomClassifier.train("tooth pain gum bleeding cavity dental infection toothache", "Dentistry");
            symptomClassifier.train("jaw pain wisdom tooth mouth ulcer dental checkup", "Dentistry");

            // Pulmonology
            symptomClassifier.train("breathing difficulty asthma wheezing chronic cough lung", "Pulmonology");
            symptomClassifier.train("chest congestion pneumonia bronchitis tuberculosis", "Pulmonology");

            // Gastroenterology
            symptomClassifier.train("abdominal pain acidity ulcer liver problem digestion", "Gastroenterology");
            symptomClassifier.train("constipation bloating gallbladder jaundice hepatitis", "Gastroenterology");

            // Endocrinology
            symptomClassifier.train("diabetes thyroid weight gain hormone imbalance", "Endocrinology");
            symptomClassifier.train("excessive thirst frequent urination fatigue blood sugar", "Endocrinology");
        }
        private void loadSavedTrainingExamples() {
            for (String[] example : Database.loadTrainingExamples()) {
                symptomClassifier.train(example[0], example[1]);
            }
        }

        // =========================================================
        // SIDEBAR
        // =========================================================
        private JPanel buildSidebar() {
            JPanel sidebar = new JPanel();
            sidebar.setPreferredSize(new Dimension(210, 0));
            sidebar.setBackground(SIDEBAR_BG);
            sidebar.setLayout(new BoxLayout(sidebar, BoxLayout.Y_AXIS));
            sidebar.setBorder(new EmptyBorder(20, 14, 20, 14));

            JLabel logo = new JLabel("\u2695  MediQueue");
            logo.setFont(FONT_LOGO);
            logo.setForeground(Color.WHITE);
            logo.setAlignmentX(Component.LEFT_ALIGNMENT);
            sidebar.add(logo);
            sidebar.add(Box.createRigidArea(new Dimension(0, 20)));

            String[] navItems = {
                    "Dashboard", "Register Patient", "Emergency Patient", "Queue Management",
                    "Emergency Queue", "Patient Details", "Doctor Management", "Reports",
                    "Patient History", "Settings"
            };

            JPanel navList = new JPanel();
            navList.setOpaque(false);
            navList.setLayout(new BoxLayout(navList, BoxLayout.Y_AXIS));
            for (String item : navItems) {
                RoundedPanel btn = navButton(item);
                navButtons.put(item, btn);
                navList.add(btn);
                navList.add(Box.createRigidArea(new Dimension(0, 4)));
            }

            JScrollPane navScroll = new JScrollPane(navList);
            navScroll.setBorder(null);
            navScroll.setOpaque(false);
            navScroll.getViewport().setOpaque(false);
            navScroll.setVerticalScrollBarPolicy(JScrollPane.VERTICAL_SCROLLBAR_AS_NEEDED);
            sidebar.add(navScroll);

            highlightNav("Dashboard");
            return sidebar;
        }

        private RoundedPanel navButton(String text) {
            RoundedPanel item = new RoundedPanel(10, SIDEBAR_BG);
            item.setLayout(new BorderLayout());
            item.setMaximumSize(new Dimension(190, 34));
            item.setPreferredSize(new Dimension(190, 34));
            item.setAlignmentX(Component.LEFT_ALIGNMENT);
            item.setCursor(new Cursor(Cursor.HAND_CURSOR));

            JLabel label = new JLabel("  " + text);
            label.setFont(FONT_NAV);
            label.setForeground(new Color(0xB9C2D0));
            label.setCursor(new Cursor(Cursor.HAND_CURSOR));
            item.add(label, BorderLayout.CENTER);

            // Attach the same handler to BOTH panel and label - the label fully
            // covers the panel, so clicks land on the label; without this, the
            // panel's own listener would never fire.
            MouseAdapter handler = new MouseAdapter() {
                @Override
                public void mouseClicked(MouseEvent e) {
                    activeView = text;
                    cardLayout.show(cardsContainer, text);
                    highlightNav(text);
                    onViewShown(text);
                }

                @Override
                public void mouseEntered(MouseEvent e) {
                    if (!activeView.equals(text))
                        item.setBackgroundColor(SIDEBAR_HOVER);
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    if (!activeView.equals(text))
                        item.setBackgroundColor(SIDEBAR_BG);
                }
            };
            item.addMouseListener(handler);
            label.addMouseListener(handler);

            return item;
        }

        private void highlightNav(String active) {
            for (Map.Entry<String, RoundedPanel> entry : navButtons.entrySet()) {
                boolean isActive = entry.getKey().equals(active);
                entry.getValue().setBackgroundColor(isActive ? SIDEBAR_ACTIVE : SIDEBAR_BG);
                JLabel label = (JLabel) entry.getValue().getComponent(0);
                label.setForeground(isActive ? Color.WHITE : new Color(0xB9C2D0));
            }
        }

        // Refresh data whenever a tab is opened, and generate live token previews
        private void onViewShown(String view) {
            switch (view) {
                case "Register Patient":
                    regTokenPreview.setText(peekRegularToken());
                    regDateTime.setText(LocalDateTime.now().format(DT_FMT));
                    refreshDoctorCombo(regDoctor);
                    break;
                case "Emergency Patient":
                    emgTokenPreview.setText(peekEmergencyToken());
                    emgDateTime.setText(LocalDateTime.now().format(DT_FMT));
                    refreshDoctorCombo(emgDoctor);
                    break;
                default:
                    refreshAll();






            }
        }

        // =========================================================
        // SHARED HELPERS: stat cards, labels, fields
        // =========================================================
        private JLabel statValueLabel(String text, Color color) {
            JLabel l = new JLabel(text);
            l.setFont(FONT_STAT);
            l.setForeground(color);
            return l;
        }

        private RoundedPanel statCard(String label, JLabel valueLabel, String emoji) {
            RoundedPanel card = new RoundedPanel(16, cardColor);
            card.setLayout(new BorderLayout());
            card.setBorder(new EmptyBorder(14, 16, 14, 16));

            JLabel emojiLabel = new JLabel(emoji);
            emojiLabel.setFont(new Font("SansSerif", Font.PLAIN, 18));

            JPanel textPanel = new JPanel();
            textPanel.setOpaque(false);
            textPanel.setLayout(new BoxLayout(textPanel, BoxLayout.Y_AXIS));
            JLabel top = new JLabel(label);
            top.setFont(FONT_LABEL);
            top.setForeground(TEXT_MUTED);
            top.setAlignmentX(Component.LEFT_ALIGNMENT);
            valueLabel.setAlignmentX(Component.LEFT_ALIGNMENT);
            textPanel.add(top);
            textPanel.add(Box.createRigidArea(new Dimension(0, 4)));
            textPanel.add(valueLabel);

            JPanel header = new JPanel(new BorderLayout());
            header.setOpaque(false);
            header.add(emojiLabel, BorderLayout.WEST);

            card.add(header, BorderLayout.NORTH);
            card.add(textPanel, BorderLayout.CENTER);
            return card;
        }

        private JLabel viewTitle(String text, Color color) {
            JLabel t = new JLabel(text);
            t.setFont(FONT_TITLE);
            t.setForeground(color);
            return t;
        }

        private JLabel mutedLabel(String text) {
            JLabel l = new JLabel(text);
            l.setFont(FONT_LABEL);
            l.setForeground(TEXT_MUTED);
            return l;
        }

        private JTextField styledTextField(int cols) {
            JTextField field = new JTextField(cols);
            field.setFont(FONT_LABEL);
            field.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createLineBorder(BORDER, 1, true),
                    new EmptyBorder(6, 8, 6, 8)));
            return field;
        }

        private RoundedPanel card(int radius) {
            RoundedPanel p = new RoundedPanel(radius, cardColor);
            p.setBorder(new EmptyBorder(16, 18, 16, 18));
            return p;
        }

        private JTable styledTable(DefaultTableModel model) {
            JTable table = new JTable(model);
            table.setRowHeight(28);
            table.setFont(FONT_LABEL);
            table.getTableHeader().setFont(FONT_BOLD);
            table.setGridColor(BORDER);
            table.setSelectionBackground(new Color(0xE1F5EE));
            table.setSelectionForeground(TEXT_MAIN);
            return table;
        }

        // =========================================================
        // 1. DASHBOARD
        // =========================================================
        private JPanel buildDashboardView() {
            JPanel view = new JPanel(new BorderLayout(0, 16));
            view.setOpaque(false);
            view.add(viewTitle("Hospital Queue Dashboard", TEXT_MAIN), BorderLayout.NORTH);

            JPanel cards = new JPanel(new GridLayout(1, 5, 12, 0));
            cards.setOpaque(false);

            dashTotalReg = statValueLabel("0", TEXT_MAIN);
            dashWaiting = statValueLabel("0", TEXT_MAIN);
            dashEmergency = statValueLabel("0", DANGER);
            dashServedToday = statValueLabel("0", ACCENT);
            dashDoctorsAvail = statValueLabel("0", ACCENT);

            cards.add(statCard("Total Registered", dashTotalReg, "\uD83D\uDC65"));
            cards.add(statCard("Patients Waiting", dashWaiting, "\u23F3"));
            cards.add(statCard("Emergency Patients", dashEmergency, "\uD83D\uDEA8"));
            cards.add(statCard("Served Today", dashServedToday, "\u2705"));
            cards.add(statCard("Doctors Available", dashDoctorsAvail, "\uD83D\uDC68\u200D\u2695\uFE0F"));

            JPanel wrap = new JPanel(new BorderLayout());
            wrap.setOpaque(false);
            wrap.add(cards, BorderLayout.NORTH);
            view.add(wrap, BorderLayout.CENTER);
            return view;
        }

        // =========================================================
        // 2. REGISTER PATIENT
        // =========================================================
        private JPanel buildRegisterPatientView() {
            JPanel view = new JPanel(new BorderLayout(0, 16));
            view.setOpaque(false);
            view.add(viewTitle("Register Patient", TEXT_MAIN), BorderLayout.NORTH);

            RoundedPanel form = card(16);
            form.setLayout(new GridBagLayout());
            GridBagConstraints gbc = new GridBagConstraints();
            gbc.insets = new Insets(8, 8, 8, 8);
            gbc.fill = GridBagConstraints.HORIZONTAL;
            gbc.anchor = GridBagConstraints.WEST;

            regTokenPreview = statValueLabel(peekRegularToken(), ACCENT);
            regTokenPreview.setFont(FONT_BOLD);
            regDateTime = mutedLabel(LocalDateTime.now().format(DT_FMT));

            regName = styledTextField(16);
            regAge = styledTextField(6);
            regPhone = styledTextField(14);
            regDisease = styledTextField(16);
            regGender = new JComboBox<>(new String[] { "Male", "Female", "Other" });
            regDoctor = new JComboBox<>();
            refreshDoctorCombo(regDoctor);
            JLabel regSuggestion = mutedLabel("");
            regDisease.addFocusListener(new java.awt.event.FocusAdapter() {
                @Override
                public void focusLost(java.awt.event.FocusEvent e) {
                    autoAssignDoctor(regDisease.getText(), regDoctor, regSuggestion);
                }
            });

            int row = 0;
            gbc.gridy = row;
            gbc.gridx = 0;
            form.add(mutedLabel("Patient ID (token):"), gbc);
            gbc.gridx = 1;
            form.add(regTokenPreview, gbc);
            gbc.gridx = 2;
            form.add(mutedLabel("Date & Time:"), gbc);
            gbc.gridx = 3;
            form.add(regDateTime, gbc);

            row++;
            gbc.gridy = row;
            gbc.gridx = 0;
            form.add(mutedLabel("Name:"), gbc);
            gbc.gridx = 1;
            form.add(regName, gbc);
            gbc.gridx = 2;
            form.add(mutedLabel("Age:"), gbc);
            gbc.gridx = 3;
            form.add(regAge, gbc);

            row++;
            gbc.gridy = row;
            gbc.gridx = 0;
            form.add(mutedLabel("Gender:"), gbc);
            gbc.gridx = 1;
            form.add(regGender, gbc);
            gbc.gridx = 2;
            form.add(mutedLabel("Phone Number:"), gbc);
            gbc.gridx = 3;
            form.add(regPhone, gbc);

            row++;
            gbc.gridy = row;
            gbc.gridx = 0;
            form.add(mutedLabel("Disease / Problem:"), gbc);
            gbc.gridx = 1;
            form.add(regDisease, gbc);
            gbc.gridx = 2;
            form.add(mutedLabel("Doctor:"), gbc);
            gbc.gridx = 3;
            form.add(regDoctor, gbc);

            row++;
            gbc.gridy = row;
            gbc.gridx = 3;
            form.add(regSuggestion, gbc);
            JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
            btnRow.setOpaque(false);
            RoundedButton saveBtn = new RoundedButton("Save", ACCENT, ACCENT_DARK);
            RoundedButton clearBtn = new RoundedButton("Clear", TEXT_MUTED, TEXT_MUTED.darker());
            RoundedButton backBtn = new RoundedButton("Back", SIDEBAR_BG, SIDEBAR_HOVER);

            saveBtn.addActionListener(e -> {
                if (regName.getText().trim().isEmpty()) {
                    JOptionPane.showMessageDialog(this, "Please enter the patient's name.");
                    return;
                }
                Patient p = new Patient(nextRegularToken(), regName.getText().trim(),
                        parseAge(regAge.getText()), (String) regGender.getSelectedItem(),
                        regPhone.getText().trim(), regDisease.getText().trim(),
                        (String) regDoctor.getSelectedItem(), LocalDateTime.now(), null);
                Database.savePatient(p);

                allPatients.add(p);
                regularQueue.offer(p);
                incrementDoctorLoad(p.doctor);
                JOptionPane.showMessageDialog(this, "Patient registered with token " + p.token);
                showQrDialog(p.token);           // <-- ADD THIS LINE
                clearRegisterForm();
                refreshAll();
            });
            clearBtn.addActionListener(e -> clearRegisterForm());
            backBtn.addActionListener(e -> {
                activeView = "Dashboard";
                cardLayout.show(cardsContainer, "Dashboard");
                highlightNav("Dashboard");
            });

            btnRow.add(saveBtn);
            btnRow.add(clearBtn);
            btnRow.add(backBtn);
            gbc.gridy = row;
            gbc.gridx = 0;
            gbc.gridwidth = 4;
            form.add(btnRow, gbc);

            view.add(form, BorderLayout.CENTER);
            return view;
        }

        private void clearRegisterForm() {
            regName.setText("");
            regAge.setText("");
            regPhone.setText("");
            regDisease.setText("");
            regGender.setSelectedIndex(0);
            regTokenPreview.setText(peekRegularToken());
            regDateTime.setText(LocalDateTime.now().format(DT_FMT));
        }

        // =========================================================
        // 3. EMERGENCY PATIENT
        // =========================================================
        private JPanel buildEmergencyPatientView() {
            JPanel view = new JPanel(new BorderLayout(0, 16));
            view.setOpaque(false);
            view.add(viewTitle("Emergency Patient", DANGER), BorderLayout.NORTH);

            RoundedPanel form = card(16);
            form.setLayout(new GridBagLayout());
            GridBagConstraints gbc = new GridBagConstraints();
            gbc.insets = new Insets(8, 8, 8, 8);
            gbc.fill = GridBagConstraints.HORIZONTAL;
            gbc.anchor = GridBagConstraints.WEST;

            emgTokenPreview = statValueLabel(peekEmergencyToken(), DANGER);
            emgTokenPreview.setFont(FONT_BOLD);
            emgDateTime = mutedLabel(LocalDateTime.now().format(DT_FMT));

            emgName = styledTextField(16);
            emgAge = styledTextField(6);
            emgPhone = styledTextField(14);
            emgDisease = styledTextField(16);
            emgGender = new JComboBox<>(new String[] { "Male", "Female", "Other" });
            emgDoctor = new JComboBox<>();
            refreshDoctorCombo(emgDoctor);
            emgLevel = new JComboBox<>(new String[] { "Critical", "High", "Medium" });
            JLabel emgSuggestion = mutedLabel("");
            emgDisease.addFocusListener(new java.awt.event.FocusAdapter() {
                @Override
                public void focusLost(java.awt.event.FocusEvent e) {
                    autoAssignDoctor(emgDisease.getText(), emgDoctor, emgSuggestion);
                }
            });
            int row = 0;
            gbc.gridy = row;
            gbc.gridx = 0;
            form.add(mutedLabel("Patient ID (token):"), gbc);
            gbc.gridx = 1;
            form.add(emgTokenPreview, gbc);
            gbc.gridx = 2;
            form.add(mutedLabel("Date & Time:"), gbc);
            gbc.gridx = 3;
            form.add(emgDateTime, gbc);

            row++;
            gbc.gridy = row;
            gbc.gridx = 0;
            form.add(mutedLabel("Name:"), gbc);
            gbc.gridx = 1;
            form.add(emgName, gbc);
            gbc.gridx = 2;
            form.add(mutedLabel("Age:"), gbc);
            gbc.gridx = 3;
            form.add(emgAge, gbc);

            row++;
            gbc.gridy = row;
            gbc.gridx = 0;
            form.add(mutedLabel("Gender:"), gbc);
            gbc.gridx = 1;
            form.add(emgGender, gbc);
            gbc.gridx = 2;
            form.add(mutedLabel("Phone Number:"), gbc);
            gbc.gridx = 3;
            form.add(emgPhone, gbc);

            row++;
            gbc.gridy = row;
            gbc.gridx = 0;
            form.add(mutedLabel("Disease / Problem:"), gbc);
            gbc.gridx = 1;
            form.add(emgDisease, gbc);
            gbc.gridx = 2;
            form.add(mutedLabel("Doctor:"), gbc);
            gbc.gridx = 3;
            form.add(emgDoctor, gbc);
            row++;
            gbc.gridy = row;
            gbc.gridx = 3;
            form.add(emgSuggestion, gbc);

            row++;
            gbc.gridy = row;
            gbc.gridx = 0;
            form.add(mutedLabel("Emergency Level:"), gbc);
            gbc.gridx = 1;
            form.add(emgLevel, gbc);

            row++;
            RoundedButton addBtn = new RoundedButton("Add to Emergency Queue", DANGER, DANGER.darker());
            addBtn.addActionListener(e -> {
                if (emgName.getText().trim().isEmpty()) {
                    JOptionPane.showMessageDialog(this, "Please enter the patient's name.");
                    return;
                }
                Patient p = new Patient(nextEmergencyToken(), emgName.getText().trim(),
                        parseAge(emgAge.getText()), (String) emgGender.getSelectedItem(),
                        emgPhone.getText().trim(), emgDisease.getText().trim(),
                        (String) emgDoctor.getSelectedItem(), LocalDateTime.now(),
                        (String) emgLevel.getSelectedItem());
//            currentlyServingToken = p.token;     // <-- ADD THIS LINE
                Database.savePatient(p);
                allPatients.add(p);
                emergencyQueue.offer(p);
                incrementDoctorLoad(p.doctor);
                JOptionPane.showMessageDialog(this, "Emergency patient added with token " + p.token);
//                showQrDialog(p.token);           // <-- ADD THIS LINE
                clearEmergencyForm();
                refreshAll();
            });
            gbc.gridy = row;
            gbc.gridx = 0;
            gbc.gridwidth = 4;
            form.add(addBtn, gbc);

            view.add(form, BorderLayout.CENTER);
            return view;
        }

        private void clearEmergencyForm() {
            emgName.setText("");
            emgAge.setText("");
            emgPhone.setText("");
            emgDisease.setText("");
            emgGender.setSelectedIndex(0);
            emgLevel.setSelectedIndex(0);
            emgTokenPreview.setText(peekEmergencyToken());
            emgDateTime.setText(LocalDateTime.now().format(DT_FMT));
        }

        // =========================================================
        // 4. QUEUE MANAGEMENT
        // =========================================================
        private JPanel buildQueueManagementView() {
            JPanel view = new JPanel(new BorderLayout(0, 16));
            view.setOpaque(false);
            view.add(viewTitle("Queue Management", TEXT_MAIN), BorderLayout.NORTH);

            queueTableModel = new DefaultTableModel(new Object[] { "Token", "Name", "Doctor", "Status" }, 0) {
                @Override
                public boolean isCellEditable(int r, int c) {
                    return false;
                }
            };
            queueTable = styledTable(queueTableModel);

            RoundedPanel wrapper = card(16);
            wrapper.setLayout(new BorderLayout(0, 10));
            wrapper.add(new JScrollPane(queueTable), BorderLayout.CENTER);

            JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
            btnRow.setOpaque(false);
            RoundedButton serveBtn = new RoundedButton("Serve Next", ACCENT, ACCENT_DARK);
            RoundedButton noShowBtn = new RoundedButton("No-Show (Push Back)", SIDEBAR_BG, SIDEBAR_HOVER);
            RoundedButton removeBtn = new RoundedButton("Remove Patient", DANGER, DANGER.darker());
            RoundedButton refreshBtn = new RoundedButton("Refresh", SIDEBAR_BG, SIDEBAR_HOVER);

            serveBtn.addActionListener(e -> {
                if (regularQueue.isEmpty()) {
                    JOptionPane.showMessageDialog(this, "No regular patients waiting.");
                    return;
                }

                Patient p = regularQueue.poll();
                currentlyServingToken = p.token;     // <-- ADD THIS LINE
                decrementDoctorLoad(p.doctor);
                p.status = "Served";
                Database.updateStatus(p.token, p.status);
                totalServedToday++;
                waitTimes.add(java.time.Duration.between(p.registeredAt, LocalDateTime.now()).getSeconds());
                Toast.show(this, "Now Serving: Token " + p.token + "  (" + p.name + " → " + p.doctor + ")", ACCENT);
                refreshAll();
            });

            removeBtn.addActionListener(e -> {
                int row = queueTable.getSelectedRow();
                if (row < 0) {
                    JOptionPane.showMessageDialog(this, "Select a patient row first.");
                    return;
                }
                String token = (String) queueTableModel.getValueAt(row, 0);
                regularQueue.removeIf(p -> p.token.equals(token));
                allPatients.stream().filter(p -> p.token.equals(token))
                        .forEach(p -> p.status = "Removed");
                Database.updateStatus(token, "Removed");
                refreshAll();
            });
            noShowBtn.addActionListener(e -> {
                int row = queueTable.getSelectedRow();
                if (row < 0) {
                    JOptionPane.showMessageDialog(this, "Select a patient row first.");
                    return;
                }
                String token = (String) queueTableModel.getValueAt(row, 0);

                Patient noShowPatient = null;
                for (Patient p : regularQueue) {
                    if (p.token.equals(token)) {
                        noShowPatient = p;
                        break;
                    }
                }

                if (noShowPatient == null) {
                    JOptionPane.showMessageDialog(this, "Patient not found in queue.");
                    return;
                }

                // Remove from current position
                List<Patient> tempList = new ArrayList<>(regularQueue);
                tempList.remove(noShowPatient);

                // Push back by 3 positions (or to the end if queue is shorter)
                int pushBackPositions = 3;
                int newIndex = Math.min(pushBackPositions, tempList.size());
                tempList.add(newIndex, noShowPatient);

                regularQueue.clear();
                regularQueue.addAll(tempList);

                Toast.show(this, "No-show: Token " + noShowPatient.token + " moved back " + pushBackPositions + " positions", DANGER);
                refreshAll();
            });
            refreshBtn.addActionListener(e -> refreshAll());

            btnRow.add(serveBtn);
            btnRow.add(noShowBtn);
            btnRow.add(removeBtn);
            btnRow.add(refreshBtn);
            wrapper.add(btnRow, BorderLayout.SOUTH);

            view.add(wrapper, BorderLayout.CENTER);
            return view;
        }

        // =========================================================
        // 5. EMERGENCY QUEUE
        // =========================================================
        private JPanel buildEmergencyQueueView() {
            JPanel view = new JPanel(new BorderLayout(0, 16));
            view.setOpaque(false);
            view.add(viewTitle("Emergency Queue", DANGER), BorderLayout.NORTH);

            emergencyTableModel = new DefaultTableModel(new Object[] { "Priority", "Token", "Name" ,"Doctor"}, 0) {
                @Override
                public boolean isCellEditable(int r, int c) {
                    return false;
                }
            };
            emergencyTable = styledTable(emergencyTableModel);

            RoundedPanel wrapper = card(16);
            wrapper.setLayout(new BorderLayout(0, 10));
            wrapper.add(new JScrollPane(emergencyTable), BorderLayout.CENTER);

            JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
            btnRow.setOpaque(false);
            RoundedButton serveBtn = new RoundedButton("Serve Emergency", DANGER, DANGER.darker());
            RoundedButton removeBtn = new RoundedButton("Remove", SIDEBAR_BG, SIDEBAR_HOVER);

            serveBtn.addActionListener(e -> {
                if (emergencyQueue.isEmpty()) {
                    JOptionPane.showMessageDialog(this, "No emergency patients waiting.");
                    return;
                }
                Patient p = emergencyQueue.poll();
                p.status = "Served";
                Database.updateStatus(p.token, p.status);
                totalServedToday++;
                waitTimes.add(java.time.Duration.between(p.registeredAt, LocalDateTime.now()).getSeconds());
                Toast.show(this, "EMERGENCY — Now Serving: Token " + p.token + "  (" + p.name + ")", DANGER);
                refreshAll();
            });

            removeBtn.addActionListener(e -> {
                int row = emergencyTable.getSelectedRow();
                if (row < 0) {
                    JOptionPane.showMessageDialog(this, "Select a patient row first.");
                    return;
                }
                String token = (String) emergencyTableModel.getValueAt(row, 1);
                emergencyQueue.removeIf(p -> p.token.equals(token));
                allPatients.stream().filter(p -> p.token.equals(token))
                        .forEach(p -> p.status = "Removed");
                Database.updateStatus(token, "Removed");
                refreshAll();
            });

            btnRow.add(serveBtn);
            btnRow.add(removeBtn);
            wrapper.add(btnRow, BorderLayout.SOUTH);

            view.add(wrapper, BorderLayout.CENTER);
            return view;
        }

        // =========================================================
        // 6. PATIENT DETAILS
        // =========================================================
        private JPanel buildPatientDetailsView() {
            JPanel view = new JPanel(new BorderLayout(0, 16));
            view.setOpaque(false);
            view.add(viewTitle("Patient Details", TEXT_MAIN), BorderLayout.NORTH);

            RoundedPanel panel = card(16);
            panel.setLayout(new BorderLayout(0, 12));

            JPanel searchRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
            searchRow.setOpaque(false);
            searchType = new JComboBox<>(new String[] { "Token", "Name", "Phone" });
            searchField = styledTextField(18);
            RoundedButton searchBtn = new RoundedButton("Search", ACCENT, ACCENT_DARK);

            searchBtn.addActionListener(e -> doSearch());

            searchRow.add(mutedLabel("Search by:"));
            searchRow.add(searchType);
            searchRow.add(searchField);
            searchRow.add(searchBtn);

            searchResultArea = new JTextArea(16, 50);
            searchResultArea.setEditable(false);
            searchResultArea.setFont(new Font("Monospaced", Font.PLAIN, 13));
            searchResultArea.setBorder(new EmptyBorder(10, 10, 10, 10));
            searchResultArea.setText("Search results will appear here.");

            panel.add(searchRow, BorderLayout.NORTH);
            panel.add(new JScrollPane(searchResultArea), BorderLayout.CENTER);

            view.add(panel, BorderLayout.CENTER);
            return view;
        }

        private void doSearch() {
            String query = searchField.getText().trim();
            if (query.isEmpty()) {
                searchResultArea.setText("Enter a value to search for.");
                return;
            }
            String type = (String) searchType.getSelectedItem();
            List<Patient> matches = new ArrayList<>();
            for (Patient p : allPatients) {
                boolean match = false;
                if ("Token".equals(type))
                    match = p.token.equalsIgnoreCase(query);
                else if ("Name".equals(type))
                    match = p.name.toLowerCase().contains(query.toLowerCase());
                else if ("Phone".equals(type))
                    match = p.phone.contains(query);
                if (match)
                    matches.add(p);
            }
            if (matches.isEmpty()) {
                searchResultArea.setText("No patient found matching \"" + query + "\".");
                return;
            }
            StringBuilder sb = new StringBuilder();
            for (Patient p : matches) {
                String queueStatus;
                if ("Served".equals(p.status))
                    queueStatus = "Served";
                else if ("Removed".equals(p.status))
                    queueStatus = "Removed from queue";
                else if (p.emergencyLevel != null)
                    queueStatus = "Waiting in Emergency Queue";
                else
                    queueStatus = "Waiting in Regular Queue";

                sb.append("Token:        ").append(p.token).append("\n");
                sb.append("Name:         ").append(p.name).append("\n");
                sb.append("Age:          ").append(p.age).append("\n");
                sb.append("Gender:       ").append(p.gender).append("\n");
                sb.append("Phone:        ").append(p.phone).append("\n");
                sb.append("Disease:      ").append(p.disease).append("\n");
                sb.append("Doctor:       ").append(p.doctor).append("\n");
                sb.append("Registered:   ").append(p.registeredAt.format(DT_FMT)).append("\n");
                sb.append("Emergency:    ").append(p.emergencyLevel == null ? "No" : p.emergencyLevel).append("\n");
                sb.append("Queue status: ").append(queueStatus).append("\n");
                sb.append("--------------------------------------\n");
            }
            searchResultArea.setText(sb.toString());
        }

        // =========================================================
        // 7. DOCTOR MANAGEMENT
        // =========================================================
        private JPanel buildDoctorManagementView() {
            JPanel view = new JPanel(new BorderLayout(0, 16));
            view.setOpaque(false);
            view.add(viewTitle("Doctor Management", TEXT_MAIN), BorderLayout.NORTH);

            JPanel body = new JPanel(new BorderLayout(0, 14));
            body.setOpaque(false);

            RoundedPanel form = card(16);
            form.setLayout(new GridBagLayout());
            GridBagConstraints gbc = new GridBagConstraints();
            gbc.insets = new Insets(6, 8, 6, 8);
            gbc.fill = GridBagConstraints.HORIZONTAL;
            gbc.anchor = GridBagConstraints.WEST;

            docNameField = styledTextField(14);
            docDeptField = styledTextField(14);
            docAvailField = new JComboBox<>(new String[] { "Available", "Unavailable" });

            gbc.gridy = 0;
            gbc.gridx = 0;
            form.add(mutedLabel("Doctor Name:"), gbc);
            gbc.gridx = 1;
            form.add(docNameField, gbc);
            gbc.gridx = 2;
            form.add(mutedLabel("Department:"), gbc);
            gbc.gridx = 3;
            form.add(docDeptField, gbc);
            gbc.gridx = 4;
            form.add(mutedLabel("Availability:"), gbc);
            gbc.gridx = 5;
            form.add(docAvailField, gbc);

            JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
            btnRow.setOpaque(false);
            RoundedButton addBtn = new RoundedButton("Add", ACCENT, ACCENT_DARK);
            RoundedButton updateBtn = new RoundedButton("Update", SIDEBAR_BG, SIDEBAR_HOVER);
            RoundedButton deleteBtn = new RoundedButton("Delete", DANGER, DANGER.darker());

            addBtn.addActionListener(e -> {
                if (docNameField.getText().trim().isEmpty()) {
                    JOptionPane.showMessageDialog(this, "Enter a doctor name.");
                    return;
                }
                doctors.add(new Doctor(nextDoctorId(), docNameField.getText().trim(),
                        docDeptField.getText().trim(), (String) docAvailField.getSelectedItem()));
                clearDoctorForm();
                refreshDoctorsTable();
            });

            updateBtn.addActionListener(e -> {
                if (selectedDoctorIndex < 0 || selectedDoctorIndex >= doctors.size()) {
                    JOptionPane.showMessageDialog(this, "Select a doctor row first.");
                    return;
                }
                Doctor d = doctors.get(selectedDoctorIndex);
                d.name = docNameField.getText().trim();
                d.department = docDeptField.getText().trim();
                d.availability = (String) docAvailField.getSelectedItem();
                refreshDoctorsTable();
            });

            deleteBtn.addActionListener(e -> {
                int row = doctorTable.getSelectedRow();
                if (row < 0) {
                    JOptionPane.showMessageDialog(this, "Select a doctor row first.");
                    return;
                }
                doctors.remove(row);
                selectedDoctorIndex = -1;
                clearDoctorForm();
                refreshDoctorsTable();
            });

            btnRow.add(addBtn);
            btnRow.add(updateBtn);
            btnRow.add(deleteBtn);
            gbc.gridy = 1;
            gbc.gridx = 0;
            gbc.gridwidth = 6;
            form.add(btnRow, gbc);

            doctorTableModel = new DefaultTableModel(
                    new Object[] { "Doctor ID", "Name", "Department", "Availability","Current Load" }, 0) {
                @Override
                public boolean isCellEditable(int r, int c) {
                    return false;
                }
            };
            doctorTable = styledTable(doctorTableModel);
            doctorTable.getSelectionModel().addListSelectionListener(e -> {
                int row = doctorTable.getSelectedRow();
                if (row >= 0 && row < doctors.size()) {
                    selectedDoctorIndex = row;
                    Doctor d = doctors.get(row);
                    docNameField.setText(d.name);
                    docDeptField.setText(d.department);
                    docAvailField.setSelectedItem(d.availability);
                }
            });

            RoundedPanel tableWrap = card(16);

            tableWrap.setLayout(new BorderLayout());
            tableWrap.add(new JScrollPane(doctorTable), BorderLayout.CENTER);
            RoundedPanel trainForm = card(16);
            trainForm.setLayout(new GridBagLayout());
            GridBagConstraints tgbc = new GridBagConstraints();
            tgbc.insets = new Insets(6, 8, 6, 8);
            tgbc.fill = GridBagConstraints.HORIZONTAL;
            tgbc.anchor = GridBagConstraints.WEST;

            JTextField trainSymptomField = styledTextField(30);
            JTextField trainDeptField = styledTextField(18);
            JLabel trainStatusLabel = mutedLabel("");

            tgbc.gridy = 0;
            tgbc.gridx = 0;
            trainForm.add(mutedLabel("Teach new symptom phrase:"), tgbc);
            tgbc.gridx = 1;
            trainForm.add(trainSymptomField, tgbc);
            tgbc.gridx = 2;
            trainForm.add(mutedLabel("Department:"), tgbc);
            tgbc.gridx = 3;
            trainForm.add(trainDeptField, tgbc);

            RoundedButton trainBtn = new RoundedButton("Train Model", ACCENT, ACCENT_DARK);
            trainBtn.addActionListener(e -> {
                String symptomText = trainSymptomField.getText().trim();
                String dept = trainDeptField.getText().trim();

                if (symptomText.isEmpty() || dept.isEmpty()) {
                    trainStatusLabel.setText("Enter both symptom phrase and department.");
                    return;
                }

                symptomClassifier.train(symptomText, dept);
                Database.saveTrainingExample(symptomText, dept);   // NEW LINE — permanent save
                trainStatusLabel.setText("Learned: \"" + symptomText + "\" → " + dept);
                trainSymptomField.setText("");
                trainDeptField.setText("");
            });

            tgbc.gridy = 1;
            tgbc.gridx = 0;
            tgbc.gridwidth = 2;
            trainForm.add(trainBtn, tgbc);
            tgbc.gridx = 2;
            tgbc.gridwidth = 2;
            trainForm.add(trainStatusLabel, tgbc);
// ===== END NEW =====

            body.add(form, BorderLayout.NORTH);
            body.add(tableWrap, BorderLayout.CENTER);
            body.add(trainForm, BorderLayout.SOUTH);
            view.add(body, BorderLayout.CENTER);
            return view;
        }

        private void clearDoctorForm() {
            docNameField.setText("");
            docDeptField.setText("");
            docAvailField.setSelectedIndex(0);
        }

        // =========================================================
        // 8. REPORTS
        // =========================================================
        private JPanel buildReportsView() {
            JPanel view = new JPanel(new BorderLayout(0, 16));
            view.setOpaque(false);
            view.add(viewTitle("Reports", TEXT_MAIN), BorderLayout.NORTH);

            JPanel grid = new JPanel(new GridLayout(2, 2, 14, 14));
            grid.setOpaque(false);

            repPatientsToday = statValueLabel("0", TEXT_MAIN);
            repEmergencyCases = statValueLabel("0", DANGER);
            repAvgWait = statValueLabel("0s", TEXT_MAIN);
            repTotalServed = statValueLabel("0", ACCENT);

            grid.add(statCard("Patients Today", repPatientsToday, "\uD83D\uDCC5"));
            grid.add(statCard("Emergency Cases", repEmergencyCases, "\uD83D\uDEA8"));
            grid.add(statCard("Average Waiting Time", repAvgWait, "\u23F1"));
            grid.add(statCard("Total Served", repTotalServed, "\u2705"));

            view.add(grid, BorderLayout.CENTER);
            return view;
        }

        // =========================================================
        // 9. PATIENT HISTORY
        // =========================================================
        private JPanel buildPatientHistoryView() {
            JPanel view = new JPanel(new BorderLayout(0, 16));
            view.setOpaque(false);
            view.add(viewTitle("Patient History", TEXT_MAIN), BorderLayout.NORTH);

            historyTableModel = new DefaultTableModel(
                    new Object[] { "Token", "Name", "Date", "Doctor", "Status" }, 0) {
                @Override
                public boolean isCellEditable(int r, int c) {
                    return false;
                }
            };
            JTable historyTable = styledTable(historyTableModel);

            RoundedPanel wrapper = card(16);
            wrapper.setLayout(new BorderLayout());
            wrapper.add(new JScrollPane(historyTable), BorderLayout.CENTER);

            view.add(wrapper, BorderLayout.CENTER);
            return view;
        }

        // =========================================================
        // 10. SETTINGS
        // =========================================================
        private JPanel buildSettingsView() {
            JPanel view = new JPanel(new BorderLayout(0, 16));
            view.setOpaque(false);
            view.add(viewTitle("Settings", TEXT_MAIN), BorderLayout.NORTH);

            RoundedPanel panel = card(16);
            panel.setLayout(new GridBagLayout());
            GridBagConstraints gbc = new GridBagConstraints();
            gbc.insets = new Insets(8, 8, 8, 8);
            gbc.fill = GridBagConstraints.HORIZONTAL;
            gbc.anchor = GridBagConstraints.WEST;

            hospitalNameField = styledTextField(20);
            hospitalNameField.setText(hospitalName);
            receptionistNameField = styledTextField(20);
            receptionistNameField.setText(receptionistName);
            JComboBox<String> themeBox = new JComboBox<>(new String[] { "Light", "Dark" });
            themeBox.setSelectedItem(darkMode ? "Dark" : "Light");

            gbc.gridy = 0;
            gbc.gridx = 0;
            panel.add(mutedLabel("Hospital Name:"), gbc);
            gbc.gridx = 1;
            panel.add(hospitalNameField, gbc);

            gbc.gridy = 1;
            gbc.gridx = 0;
            panel.add(mutedLabel("Receptionist Name:"), gbc);
            gbc.gridx = 1;
            panel.add(receptionistNameField, gbc);

            gbc.gridy = 2;
            gbc.gridx = 0;
            panel.add(mutedLabel("Theme:"), gbc);
            gbc.gridx = 1;
            panel.add(themeBox, gbc);

            RoundedButton saveBtn = new RoundedButton("Save Settings", ACCENT, ACCENT_DARK);
            saveBtn.addActionListener(e -> {
                hospitalName = hospitalNameField.getText().trim();
                receptionistName = receptionistNameField.getText().trim();
                boolean newDark = "Dark".equals(themeBox.getSelectedItem());
                if (newDark != darkMode) {
                    darkMode = newDark;
                    applyTheme();
                }
                JOptionPane.showMessageDialog(this, "Settings saved.");
            });

            RoundedButton resetBtn = new RoundedButton("Reset Queue", DANGER, DANGER.darker());
            resetBtn.addActionListener(e -> {
                int confirm = JOptionPane.showConfirmDialog(this,
                        "This clears all queues, patients, and statistics. Continue?",
                        "Confirm reset", JOptionPane.YES_NO_OPTION);
                if (confirm == JOptionPane.YES_OPTION) {
                    regularQueue.clear();
                    emergencyQueue.clear();
                    allPatients.clear();
                    waitTimes.clear();
                    totalServedToday = 0;
                    regularCounter = 0;
                    emergencyCounter = 0;
                    Database.clearPatients();
                    refreshAll();
                    JOptionPane.showMessageDialog(this, "Queue and statistics reset.");
                }
            });

            JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 0));
            btnRow.setOpaque(false);
            btnRow.add(saveBtn);
            btnRow.add(resetBtn);
            gbc.gridy = 3;
            gbc.gridx = 0;
            gbc.gridwidth = 2;
            panel.add(btnRow, gbc);

            view.add(panel, BorderLayout.NORTH);
            return view;
        }

        // Simple, honest theme toggle: switches the main background and card
        // color used by newly-relevant color lookups. A handful of already
        // rendered custom RoundedPanels are updated directly; a full re-skin of
        // every component would need each panel tracked in a live registry.
        private void applyTheme() {
            if (darkMode) {
                bgColor = new Color(0x1B2430);
                cardColor = new Color(0x243447);
            } else {
                bgColor = new Color(0xEFF3F2);
                cardColor = Color.WHITE;
            }
            contentWrapper.setBackground(bgColor);
            contentWrapper.repaint();
            JOptionPane.showMessageDialog(this,
                    "Theme switched. Re-open each tab to see it fully applied.");
        }

        // =========================================================
        // TOKEN / ID GENERATORS
        // =========================================================
        private String peekRegularToken() {
            return String.format("%03d", regularCounter + 1);
        }

        private String nextRegularToken() {
            regularCounter++;
            return String.format("%03d", regularCounter);
        }

        private String peekEmergencyToken() {
            return "E" + String.format("%02d", emergencyCounter + 1);
        }

        private String nextEmergencyToken() {
            emergencyCounter++;
            return "E" + String.format("%02d", emergencyCounter);
        }

        private String nextDoctorId() {
            doctorCounter++;
            return "D" + String.format("%03d", doctorCounter);
        }

        private int parseAge(String text) {
            try {
                return Integer.parseInt(text.trim());
            } catch (Exception e) {
                return 0;
            }
        }

        private static int severityRank(String level) {
            if (level == null)
                return 99;
            switch (level) {
                case "Critical":
                    return 1;
                case "High":
                    return 2;
                case "Medium":
                    return 3;
                default:
                    return 9;
            }
        }

        private void refreshDoctorCombo(JComboBox<String> combo) {
            combo.removeAllItems();
            if (doctors.isEmpty()) {
                combo.addItem("No doctors added");
                return;
            }
            for (Doctor d : doctors)
                combo.addItem(d.name);
        }
        private Doctor findLeastLoadedDoctor(String department) {
            Doctor best = null;
            for (Doctor d : doctors) {
                if (d.department.equalsIgnoreCase(department) && "Available".equals(d.availability)) {
                    if (best == null || d.currentLoad < best.currentLoad) {
                        best = d;
                    }
                }
            }
            return best;
        }
        private void incrementDoctorLoad(String doctorName) {
            for (Doctor d : doctors) {
                if (d.name.equals(doctorName)) {
                    d.currentLoad++;
                    return;
                }
            }
        }

        private void decrementDoctorLoad(String doctorName) {
            for (Doctor d : doctors) {
                if (d.name.equals(doctorName) && d.currentLoad > 0) {
                    d.currentLoad--;
                    return;
                }
            }
        }

        private void autoAssignDoctor(String diseaseText, JComboBox<String> doctorCombo, JLabel suggestionLabel) {
            if (diseaseText == null || diseaseText.trim().isEmpty()) return;

            var result = symptomClassifier.predictWithConfidence(diseaseText);
            if (result == null) return;

            String matchedDept = result.getKey();
            double confidence = result.getValue();

            Doctor chosen = findLeastLoadedDoctor(matchedDept);

            if (chosen != null) {
                doctorCombo.setSelectedItem(chosen.name);
                if (suggestionLabel != null)
                    suggestionLabel.setText(String.format("Predicted: %s (%.0f%% confidence) → %s (load: %d)",
                            matchedDept, confidence * 100, chosen.name, chosen.currentLoad));
            } else {
                if (suggestionLabel != null)
                    suggestionLabel.setText(String.format("Predicted: %s (%.0f%% confidence) — no doctor available",
                            matchedDept, confidence * 100));
            }
        }

        private void loadPatientsFromDatabase() {
            for (Patient patient : Database.loadPatients()) {
                allPatients.add(patient);
                if (patient.token.startsWith("E")) {
                    emergencyCounter = Math.max(emergencyCounter, parseTokenNumber(patient.token));
                } else {
                    regularCounter = Math.max(regularCounter, parseTokenNumber(patient.token));
                }

                if ("Waiting".equals(patient.status)) {
                    if (patient.emergencyLevel == null) {
                        regularQueue.offer(patient);
                    } else {
                        emergencyQueue.offer(patient);
                    }
                } else if ("Served".equals(patient.status)) {
                    totalServedToday++;
                    waitTimes.add(java.time.Duration.between(patient.registeredAt, LocalDateTime.now()).getSeconds());
                }
            }
        }

        private int parseTokenNumber(String token) {
            try {
                return Integer.parseInt(token.replaceAll("\\D", ""));
            } catch (NumberFormatException error) {
                return 0;
            }
        }

        // =========================================================
        // REFRESH LOGIC
        // =========================================================
        private void refreshAll() {
            recalculateDoctorLoads();   // <-- add this line
            refreshQueueTable();
            refreshEmergencyTable();
            refreshDoctorsTable();
            refreshHistoryTable();
            refreshDashboard();
            refreshReports();
        }

        private void refreshQueueTable() {
            queueTableModel.setRowCount(0);
            for (Patient p : regularQueue) {
                queueTableModel.addRow(new Object[] { p.token, p.name, p.doctor, p.status });
            }
        }


        private void refreshEmergencyTable() {
            emergencyTableModel.setRowCount(0);
            List<Patient> sorted = new ArrayList<>(emergencyQueue);
            sorted.sort(Comparator.comparingInt(p -> severityRank(p.emergencyLevel)));
            for (Patient p : sorted) {
                emergencyTableModel.addRow(new Object[] { p.emergencyLevel, p.token, p.name,p.doctor });
            }
        }

        private void refreshDoctorsTable() {
            doctorTableModel.setRowCount(0);
            for (Doctor d : doctors) {
                doctorTableModel.addRow(new Object[] { d.id, d.name, d.department, d.availability, d.currentLoad  });
            }
        }

        private void refreshHistoryTable() {
            historyTableModel.setRowCount(0);
            for (Patient p : allPatients) {
                historyTableModel.addRow(new Object[] {
                        p.token, p.name, p.registeredAt.format(DT_FMT), p.doctor, p.status
                });
            }
        }

        private void refreshDashboard() {
            dashTotalReg.setText(String.valueOf(allPatients.size()));
            dashWaiting.setText(String.valueOf(regularQueue.size()));
            dashEmergency.setText(String.valueOf(emergencyQueue.size()));
            dashServedToday.setText(String.valueOf(totalServedToday));
            long available = doctors.stream().filter(d -> "Available".equals(d.availability)).count();
            dashDoctorsAvail.setText(String.valueOf(available));
        }

        private void refreshReports() {
            repPatientsToday.setText(String.valueOf(allPatients.size()));
            long emergencyCases = allPatients.stream().filter(p -> p.emergencyLevel != null).count();
            repEmergencyCases.setText(String.valueOf(emergencyCases));
            repTotalServed.setText(String.valueOf(totalServedToday));
            double avg = waitTimes.isEmpty() ? 0 : waitTimes.stream().mapToLong(Long::longValue).average().orElse(0);
            repAvgWait.setText(String.format("%.0fs", avg));
        }
        // =========================================================
// QR CODE CHECK-IN
// =========================================================
        public static class QueueStatusInfo {
            public String yourToken;
            public String nowServing;
            public String nextToken;
            public String message;
        }

        // Called by StatusServer — must be thread-safe since HTTP requests
// arrive on a different thread than the Swing EDT.
        public synchronized QueueStatusInfo getQueueStatus(String token) {
            QueueStatusInfo info = new QueueStatusInfo();
            info.yourToken = (token == null || token.isEmpty()) ? "-" : token;
            info.nowServing = currentlyServingToken;

            List<Patient> queueList = new ArrayList<>(regularQueue);
            info.nextToken = queueList.isEmpty() ? "-" : queueList.get(0).token;

            int idx = -1;
            for (int i = 0; i < queueList.size(); i++) {
                if (queueList.get(i).token.equals(token)) { idx = i; break; }
            }

            if (idx == -1) {
                boolean served = allPatients.stream()
                        .anyMatch(p -> p.token.equals(token) && "Served".equals(p.status));
                info.message = served ? "You have already been served. Thank you!"
                        : "Token not found in the waiting queue.";
            } else if (idx == 0) {
                info.message = "You are next in line!";
            } else {
                info.message = idx + " patient(s) ahead of you.";
            }
            return info;
        }

        private String getLocalIPAddress() {
            try {
                java.util.Enumeration<java.net.NetworkInterface> ifaces = java.net.NetworkInterface.getNetworkInterfaces();
                while (ifaces.hasMoreElements()) {
                    java.net.NetworkInterface iface = ifaces.nextElement();
                    if (iface.isLoopback() || !iface.isUp()) continue;
                    java.util.Enumeration<java.net.InetAddress> addrs = iface.getInetAddresses();
                    while (addrs.hasMoreElements()) {
                        java.net.InetAddress addr = addrs.nextElement();
                        if (addr instanceof java.net.Inet4Address) return addr.getHostAddress();
                    }
                }
            } catch (Exception ignored) {}
            return "127.0.0.1";
        }

        private void showQrDialog(String token) {
            try {
                // Set -Dqueue.publicUrl=https://your-tunnel-url to override the local-IP link
                String base = System.getProperty("queue.publicUrl", "http://" + getLocalIPAddress() + ":8085");
                String url = base + "/status?token=" + token;
                java.awt.image.BufferedImage qrImage = QRCodeGenerator.generate(url, 240);

                JDialog dialog = new JDialog(this, "Patient Check-in QR Code", true);
                dialog.setLayout(new BorderLayout(10, 10));

                JLabel imgLabel = new JLabel(new ImageIcon(qrImage));
                imgLabel.setBorder(new EmptyBorder(20, 20, 10, 20));

                JLabel infoLabel = new JLabel(
                        "<html><center>Token: <b>" + token + "</b><br>Scan to check queue status<br>" +
                                "<small>" + url + "</small></center></html>", SwingConstants.CENTER);
                infoLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

                RoundedButton saveBtn = new RoundedButton("Save PNG", ACCENT, ACCENT_DARK);
                RoundedButton copyImgBtn = new RoundedButton("Copy Image", SIDEBAR_BG, SIDEBAR_HOVER);
                RoundedButton copyLinkBtn = new RoundedButton("Copy Link", SIDEBAR_BG, SIDEBAR_HOVER);
                RoundedButton waBtn = new RoundedButton("WhatsApp", ACCENT, ACCENT_DARK);
                RoundedButton mailBtn = new RoundedButton("Email", SIDEBAR_BG, SIDEBAR_HOVER);
                RoundedButton openBtn = new RoundedButton("Open in Browser", SIDEBAR_BG, SIDEBAR_HOVER);

                String shareText = "Track your hospital queue (token " + token + "): " + url;
                String previewUrl = System.getProperty("queue.publicUrl") != null
                        ? url
                        : "http://localhost:8085/status?token=" + token;
                openBtn.addActionListener(ev -> openUri(previewUrl, dialog));
                saveBtn.addActionListener(ev -> saveQrImage(qrImage, token));
                copyImgBtn.addActionListener(ev -> {
                    Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new ImageSelection(qrImage), null);
                    Toast.show(this, "QR image copied", ACCENT);
                });
                copyLinkBtn.addActionListener(ev -> {
                    Toolkit.getDefaultToolkit().getSystemClipboard()
                            .setContents(new java.awt.datatransfer.StringSelection(url), null);
                    Toast.show(this, "Link copied", ACCENT);
                });
                waBtn.addActionListener(ev -> openUri("https://wa.me/?text=" + encodeForUri(shareText), dialog));
                mailBtn.addActionListener(ev -> openUri(
                        "https://mail.google.com/mail/?view=cm&fs=1"
                                + "&su=" + encodeForUri("Your queue token " + token)
                                + "&body=" + encodeForUri(shareText),
                        dialog));

                JPanel buttons = new JPanel(new GridLayout(0, 3, 8, 8));
                buttons.setBorder(new EmptyBorder(10, 20, 15, 20));
                for (RoundedButton b : new RoundedButton[] { saveBtn, copyImgBtn, copyLinkBtn, waBtn, mailBtn, openBtn })
                    buttons.add(b);

                // BorderLayout only holds one component per region, so stack info + buttons in one panel
                JPanel south = new JPanel();
                south.setLayout(new BoxLayout(south, BoxLayout.Y_AXIS));
                south.add(infoLabel);
                south.add(buttons);

                dialog.add(imgLabel, BorderLayout.CENTER);
                dialog.add(south, BorderLayout.SOUTH);
                dialog.pack();
                dialog.setLocationRelativeTo(this);
                dialog.setVisible(true);
            } catch (Exception ex) {
                JOptionPane.showMessageDialog(this, "Could not generate QR code: " + ex.getMessage());
            }
        }

        private void recalculateDoctorLoads() {
            for (Doctor d : doctors) d.currentLoad = 0;
            for (Patient p : allPatients) {
                if ("Waiting".equals(p.status)) incrementDoctorLoad(p.doctor);
            }
        }

        private void sendApproachingAlert(Patient p, int ahead) {
            String msg = ahead == 0
                    ? "Token " + p.token + ": you're next! Please proceed to " + p.doctor + "."
                    : "Token " + p.token + ": " + ahead + " patient(s) ahead of you. Please be ready.";
            // TODO: send `msg` to p.phone via your SMS/WhatsApp provider (Twilio, Meta WhatsApp Cloud API, etc.)
            System.out.println("ALERT -> " + p.phone + ": " + msg);
        }
        private static String encodeForUri(String s) {
            return java.net.URLEncoder.encode(s, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20");
        }

        private void openUri(String uri, Component parent) {
            try {
                if (java.awt.Desktop.isDesktopSupported()
                        && java.awt.Desktop.getDesktop().isSupported(java.awt.Desktop.Action.BROWSE)) {
                    java.awt.Desktop.getDesktop().browse(new java.net.URI(uri));
                    return;
                }
                String os = System.getProperty("os.name").toLowerCase();
                if (os.contains("win")) {
                    new ProcessBuilder("rundll32", "url.dll,FileProtocolHandler", uri).start();
                } else if (os.contains("mac")) {
                    new ProcessBuilder("open", uri).start();
                } else {
                    new ProcessBuilder("xdg-open", uri).start();
                }
            } catch (Exception ex) {
                Toolkit.getDefaultToolkit().getSystemClipboard()
                        .setContents(new java.awt.datatransfer.StringSelection(uri), null);
                JOptionPane.showMessageDialog(parent,
                        "Could not open a browser. The link was copied to your clipboard:\n" + uri);
            }
        }

        private void openMail(String uri, Component parent) {
            try { java.awt.Desktop.getDesktop().mail(new java.net.URI(uri)); }
            catch (Exception ex) { JOptionPane.showMessageDialog(parent, "Could not open mail app: " + ex.getMessage()); }
        }

        private void saveQrImage(java.awt.image.BufferedImage img, String token) {
            JFileChooser chooser = new JFileChooser();
            chooser.setSelectedFile(new java.io.File("queue-token-" + token + ".png"));
            if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) return;
            java.io.File f = chooser.getSelectedFile();
            if (!f.getName().toLowerCase().endsWith(".png"))
                f = new java.io.File(f.getParentFile(), f.getName() + ".png");
            try {
                javax.imageio.ImageIO.write(img, "png", f);
                Toast.show(this, "Saved: " + f.getName(), ACCENT);
            } catch (java.io.IOException ex) {
                JOptionPane.showMessageDialog(this, "Could not save image: " + ex.getMessage());
            }
        }

        // Lets the QR image go on the system clipboard
        static class ImageSelection implements java.awt.datatransfer.Transferable {
            private final Image image;
            ImageSelection(Image image) { this.image = image; }
            public java.awt.datatransfer.DataFlavor[] getTransferDataFlavors() {
                return new java.awt.datatransfer.DataFlavor[] { java.awt.datatransfer.DataFlavor.imageFlavor };
            }
            public boolean isDataFlavorSupported(java.awt.datatransfer.DataFlavor f) {
                return java.awt.datatransfer.DataFlavor.imageFlavor.equals(f);
            }
            public Object getTransferData(java.awt.datatransfer.DataFlavor f)
                    throws java.awt.datatransfer.UnsupportedFlavorException {
                if (!isDataFlavorSupported(f)) throw new java.awt.datatransfer.UnsupportedFlavorException(f);
                return image;
            }
        }
        // =========================================================
        // CUSTOM COMPONENTS
        // =========================================================
        static class RoundedPanel extends JPanel {
            private final int radius;
            private Color bg;

            RoundedPanel(int radius, Color bg) {
                this.radius = radius;
                this.bg = bg;
                setOpaque(false);
            }

            void setBackgroundColor(Color c) {
                this.bg = c;
                repaint();
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(bg);
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), radius, radius));
                g2.dispose();
                super.paintComponent(g);
            }
        }

        static class RoundedButton extends JButton {
            private final Color base, hover;

            RoundedButton(String text, Color base, Color hover) {
                super(text);
                this.base = base;
                this.hover = hover;
                setForeground(Color.WHITE);
                setFont(new Font("SansSerif", Font.BOLD, 13));
                setFocusPainted(false);
                setBorderPainted(false);
                setContentAreaFilled(false);
                setBorder(new EmptyBorder(8, 16, 8, 16));
                setCursor(new Cursor(Cursor.HAND_CURSOR));
            }

            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(getModel().isRollover() ? hover : base);
                g2.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 10, 10));
                g2.dispose();
                super.paintComponent(g);
            }
        }

        // =========================================================
        // DATA MODELS
        // =========================================================
        static class Patient {
            String token;
            String name;
            int age;
            String gender;
            String phone;
            String disease;
            String doctor;
            LocalDateTime registeredAt;
            String emergencyLevel; // null for regular patients
            String status = "Waiting";

            Patient(String token, String name, int age, String gender, String phone,
                    String disease, String doctor, LocalDateTime registeredAt, String emergencyLevel) {
                this.token = token;
                this.name = name;
                this.age = age;
                this.gender = gender;
                this.phone = phone;
                this.disease = disease;
                this.doctor = doctor;
                this.registeredAt = registeredAt;
                this.emergencyLevel = emergencyLevel;
            }
        }

        static class Doctor {
            String id;
            String name;
            String department;
            String availability;
            int currentLoad = 0;

            Doctor(String id, String name, String department, String availability) {
                this.id = id;
                this.name = name;
                this.department = department;
                this.availability = availability;
            }
        }
        static class Toast {
            static void show(JFrame parent, String message, Color bg) {
                JWindow window = new JWindow(parent);
                JLabel label = new JLabel(message, SwingConstants.CENTER);
                label.setOpaque(true);
                label.setForeground(Color.WHITE);
                label.setBackground(bg);
                label.setFont(new Font("SansSerif", Font.BOLD, 14));
                label.setBorder(new EmptyBorder(14, 22, 14, 22));
                window.add(label);
                window.pack();

                Rectangle screen = parent.getGraphicsConfiguration().getBounds();
                window.setLocation(screen.x + screen.width - window.getWidth() - 30,
                        screen.y + screen.height - window.getHeight() - 60);
                window.setAlwaysOnTop(true);
                window.setVisible(true);

                Toolkit.getDefaultToolkit().beep();

                Timer timer = new Timer(3500, e -> window.dispose());
                timer.setRepeats(false);
                timer.start();
            }
        }
        
        public static void main(String[] args) {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
            }

            SwingUtilities.invokeLater(() -> {
                HospitalQueueGUI gui = new HospitalQueueGUI();
                gui.setVisible(true);
            });
        }
    }


