package com.eteks.sweethome3d.plugin.takeoffestimator;

import javax.swing.*;
import javax.swing.event.*;
import javax.swing.table.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.math.*;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.List;

import com.eteks.sweethome3d.model.*;
import com.eteks.sweethome3d.viewcontroller.HomeController;

/**
 * Premium Swing Dialog for Sweet Home 3D Takeoff & Cost Estimator.
 * Automatically converts and formats all dimensions, rates, and headers
 * to Feet and Inches or Metric depending on the application settings.
 */
public class TakeoffEstimatorDialog extends JDialog {
    private final Home home;
    private final HomeController controller;
    private final UserPreferences preferences;

    private static final DecimalFormat dfMoney = new DecimalFormat("$#,##0.00");
    private static final DecimalFormat dfArea = new DecimalFormat("#,##0.00 m²");
    private static final DecimalFormat dfLength = new DecimalFormat("#,##0.00 m");

    // UI State / User Inputs (Rates in USD)
    private double paintRate;
    private double flooringRate;
    private double baseboardRate;

    // Dynamic cost tables data models
    private DefaultTableModel wallsModel;
    private DefaultTableModel roomsModel;
    private DefaultTableModel furnitureModel;

    // GUI Components for Live Updates
    private JTextField txtPaintRate;
    private JTextField txtFlooringRate;
    private JTextField txtBaseboardRate;

    private JLabel lblPaintRateHeading;
    private JLabel lblFlooringRateHeading;
    private JLabel lblBaseboardRateHeading;

    private JLabel lblPaintSummaryHeading;
    private JLabel lblFlooringSummaryHeading;
    private JLabel lblBaseboardSummaryHeading;

    private JLabel lblTotalPaintCost;
    private JLabel lblTotalFlooringCost;
    private JLabel lblTotalBaseboardCost;
    private JLabel lblTotalFurnitureCost;
    private JLabel lblTotalProjectBudget;

    // Cached totals in internal units (centimeters and square centimeters)
    private double totalPaintAreaCm2 = 0;
    private double totalFlooringAreaCm2 = 0;
    private double totalBaseboardLengthCm = 0;
    private double totalFurnitureCostVal = 0;

    public TakeoffEstimatorDialog(Home home, HomeController controller, UserPreferences preferences) {
        super(Frame.getFrames().length > 0 ? Frame.getFrames()[0] : null, "Material Takeoff & Cost Estimator", false);
        this.home = home;
        this.controller = controller;
        this.preferences = preferences;

        // Initialize default rates depending on metric vs imperial setting
        if (!isMetric()) {
            paintRate = 1.20;      // $1.20 per sq ft
            flooringRate = 4.50;   // $4.50 per sq ft
            baseboardRate = 2.50;  // $2.50 per linear foot
        } else {
            paintRate = 12.50;     // $12.50 per m²
            flooringRate = 45.00;  // $45.00 per m²
            baseboardRate = 8.00;  // $8.00 per linear meter
        }

        initComponents();
        loadData();
    }

    private boolean isMetric() {
        return preferences == null || preferences.getLengthUnit() == null || preferences.getLengthUnit().isMetric();
    }

    // Centralized conversions
    private double getAreaInUnit(double cm2) {
        if (isMetric()) {
            return cm2 / 10000.0; // cm² to m²
        } else {
            return cm2 / 929.0304; // cm² to sq ft
        }
    }

    private String formatLength(float cm) {
        if (isMetric()) {
            return dfLength.format(cm / 100.0f);
        } else {
            double totalInches = cm / 2.54;
            int feet = (int) (totalInches / 12);
            double inches = totalInches - (feet * 12);
            return String.format("%d' %.1f\"", feet, inches);
        }
    }

    private String formatThickness(float cm) {
        if (isMetric()) {
            return String.format("%.1f cm", cm);
        } else {
            double inches = cm / 2.54;
            return String.format("%.1f\"", inches);
        }
    }

    private void initComponents() {
        setSize(980, 720);
        setLocationRelativeTo(getOwner());
        setLayout(new BorderLayout());
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        // --- HEADER PANEL (Premium Dark Blue Theme) ---
        JPanel headerPanel = new JPanel(new BorderLayout());
        headerPanel.setBackground(new Color(23, 37, 84)); // Deep Navy Blue
        headerPanel.setBorder(BorderFactory.createEmptyBorder(15, 20, 15, 20));

        JPanel titleSubPanel = new JPanel(new GridLayout(2, 1, 2, 2));
        titleSubPanel.setOpaque(false);
        JLabel lblTitle = new JLabel("Material Takeoff & Budget Estimator");
        lblTitle.setFont(new Font("SansSerif", Font.BOLD, 22));
        lblTitle.setForeground(Color.WHITE);
        
        String unitName = isMetric() ? "Metric (meters/m²)" : "Imperial (feet/inches/sq ft)";
        JLabel lblSub = new JLabel("Automated takeoff, live cost updates, and reporting for Sweet Home 3D | Units: " + unitName);
        lblSub.setFont(new Font("SansSerif", Font.PLAIN, 12));
        lblSub.setForeground(new Color(191, 219, 254)); // Light blue-gray

        titleSubPanel.add(lblTitle);
        titleSubPanel.add(lblSub);
        headerPanel.add(titleSubPanel, BorderLayout.WEST);

        JButton btnRefresh = new JButton("Refresh Data");
        btnRefresh.setFont(new Font("SansSerif", Font.BOLD, 12));
        btnRefresh.setBackground(new Color(37, 99, 235));
        btnRefresh.setForeground(Color.WHITE);
        btnRefresh.setFocusPainted(false);
        btnRefresh.addActionListener(e -> loadData());
        headerPanel.add(btnRefresh, BorderLayout.EAST);

        add(headerPanel, BorderLayout.NORTH);

        // --- MAIN TABS (JTabbedPane) ---
        JTabbedPane tabbedPane = new JTabbedPane();
        tabbedPane.setFont(new Font("SansSerif", Font.BOLD, 13));

        // Tab 1: Walls Panel
        tabbedPane.addTab("Walls Takeoff", createWallsPanel());

        // Tab 2: Rooms Panel
        tabbedPane.addTab("Rooms & Floors", createRoomsPanel());

        // Tab 3: Furniture Panel
        tabbedPane.addTab("Furniture & Items", createFurniturePanel());

        // Tab 4: Summary Panel
        tabbedPane.addTab("Budget Summary & Export", createSummaryPanel());

        add(tabbedPane, BorderLayout.CENTER);
    }

    private JPanel createWallsPanel() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        // Set dynamic headers depending on unit system
        String[] columns;
        if (isMetric()) {
            columns = new String[]{"Wall ID", "Level", "Length (m)", "Thickness (cm)", "Height (m)", "Gross Area (m²)", "Deductions (m²)", "Net Area (m²)"};
        } else {
            columns = new String[]{"Wall ID", "Level", "Length", "Thickness", "Height", "Gross Area (sq ft)", "Deductions (sq ft)", "Net Area (sq ft)"};
        }

        wallsModel = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int col) { return false; }
        };
        JTable table = new JTable(wallsModel);
        styleTable(table);
        panel.add(new JScrollPane(table), BorderLayout.CENTER);

        // Paint Rates Control Panel
        JPanel ratesPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 15, 5));
        ratesPanel.setBorder(BorderFactory.createTitledBorder("Wall Painting / Drywall Estimation"));
        ratesPanel.setBackground(new Color(248, 250, 252));

        String paintUnitLabel = isMetric() ? "Paint Rate per m²:" : "Paint Rate per sq ft:";
        lblPaintRateHeading = new JLabel(paintUnitLabel);
        ratesPanel.add(lblPaintRateHeading);

        txtPaintRate = new JTextField(String.format("%.2f", paintRate), 8);
        txtPaintRate.getDocument().addDocumentListener(new RateChangeListener());
        ratesPanel.add(txtPaintRate);

        lblTotalPaintCost = new JLabel("Paint Cost: $0.00");
        lblTotalPaintCost.setFont(new Font("SansSerif", Font.BOLD, 13));
        lblTotalPaintCost.setForeground(new Color(30, 41, 59));
        ratesPanel.add(Box.createHorizontalStrut(20));
        ratesPanel.add(lblTotalPaintCost);

        panel.add(ratesPanel, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel createRoomsPanel() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        // Set dynamic headers depending on unit system
        String[] columns;
        if (isMetric()) {
            columns = new String[]{"Room Name", "Level", "Floor Area (m²)", "Baseboard Perimeter (m)"};
        } else {
            columns = new String[]{"Room Name", "Level", "Floor Area (sq ft)", "Baseboard Perimeter"};
        }

        roomsModel = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int col) { return false; }
        };
        JTable table = new JTable(roomsModel);
        styleTable(table);
        panel.add(new JScrollPane(table), BorderLayout.CENTER);

        // Flooring & Trim Control Panel
        JPanel ratesPanel = new JPanel(new GridBagLayout());
        ratesPanel.setBorder(BorderFactory.createTitledBorder("Flooring & Baseboard Trim Estimation"));
        ratesPanel.setBackground(new Color(248, 250, 252));
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(8, 12, 8, 12);
        gbc.anchor = GridBagConstraints.WEST;

        gbc.gridx = 0; gbc.gridy = 0;
        String flooringUnitLabel = isMetric() ? "Flooring Rate per m²:" : "Flooring Rate per sq ft:";
        lblFlooringRateHeading = new JLabel(flooringUnitLabel);
        ratesPanel.add(lblFlooringRateHeading, gbc);
        
        gbc.gridx = 1;
        txtFlooringRate = new JTextField(String.format("%.2f", flooringRate), 8);
        txtFlooringRate.getDocument().addDocumentListener(new RateChangeListener());
        ratesPanel.add(txtFlooringRate, gbc);

        gbc.gridx = 2;
        lblTotalFlooringCost = new JLabel("Flooring Cost: $0.00");
        lblTotalFlooringCost.setFont(new Font("SansSerif", Font.BOLD, 13));
        ratesPanel.add(lblTotalFlooringCost, gbc);

        gbc.gridx = 0; gbc.gridy = 1;
        String baseboardUnitLabel = isMetric() ? "Baseboard Trim Rate per m:" : "Baseboard Trim Rate per ft:";
        lblBaseboardRateHeading = new JLabel(baseboardUnitLabel);
        ratesPanel.add(lblBaseboardRateHeading, gbc);
        
        gbc.gridx = 1;
        txtBaseboardRate = new JTextField(String.format("%.2f", baseboardRate), 8);
        txtBaseboardRate.getDocument().addDocumentListener(new RateChangeListener());
        ratesPanel.add(txtBaseboardRate, gbc);

        gbc.gridx = 2;
        lblTotalBaseboardCost = new JLabel("Baseboard Cost: $0.00");
        lblTotalBaseboardCost.setFont(new Font("SansSerif", Font.BOLD, 13));
        ratesPanel.add(lblTotalBaseboardCost, gbc);

        panel.add(ratesPanel, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel createFurniturePanel() {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));

        // Table
        String[] columns = {"Item Name", "Catalog ID", "Unit Price ($)", "Quantity", "Total Cost ($)"};
        furnitureModel = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int col) {
                return col == 2; // Allow editing the Unit Price directly in the table!
            }
        };
        JTable table = new JTable(furnitureModel);
        styleTable(table);

        // Listen for user price edits
        furnitureModel.addTableModelListener(e -> {
            if (e.getType() == TableModelEvent.UPDATE && e.getColumn() == 2) {
                int row = e.getFirstRow();
                String name = (String) furnitureModel.getValueAt(row, 0);
                Object valObj = furnitureModel.getValueAt(row, 2);
                try {
                    double newPrice = Double.parseDouble(valObj.toString().replace("$", "").trim());
                    // Find and update item prices in the model
                    for (HomePieceOfFurniture f : home.getFurniture()) {
                        if (!f.isDoorOrWindow() && f.getName().equals(name)) {
                            f.setPrice(BigDecimal.valueOf(newPrice));
                        }
                    }
                    // Recompute total furniture cost and refresh summary
                    updateFurnitureCostsFromTable();
                    recalculateEstimates();
                } catch (NumberFormatException ex) {
                    // Ignore or notify
                }
            }
        });

        panel.add(new JScrollPane(table), BorderLayout.CENTER);

        JPanel infoPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT, 15, 5));
        lblTotalFurnitureCost = new JLabel("Total Furniture Cost: $0.00");
        lblTotalFurnitureCost.setFont(new Font("SansSerif", Font.BOLD, 14));
        lblTotalFurnitureCost.setForeground(new Color(30, 41, 59));
        infoPanel.add(lblTotalFurnitureCost);
        panel.add(infoPanel, BorderLayout.SOUTH);

        return panel;
    }

    private JPanel createSummaryPanel() {
        JPanel panel = new JPanel(new BorderLayout(20, 20));
        panel.setBorder(BorderFactory.createEmptyBorder(25, 25, 25, 25));

        // Left Side: Breakdown Panel
        JPanel breakdownCard = new JPanel(new GridLayout(5, 2, 10, 15));
        breakdownCard.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(226, 232, 240), 1),
                BorderFactory.createEmptyBorder(20, 20, 20, 20)
        ));
        breakdownCard.setBackground(Color.WHITE);

        String paintLabel = isMetric() ? "Drywall & Painting (m²):" : "Drywall & Painting (sq ft):";
        lblPaintSummaryHeading = new JLabel(paintLabel);
        lblPaintSummaryHeading.setFont(new Font("SansSerif", Font.BOLD, 14));
        
        lblTotalPaintCost = new JLabel("$0.00");
        lblTotalPaintCost.setFont(new Font("SansSerif", Font.PLAIN, 14));

        String flooringLabel = isMetric() ? "Flooring Area (m²):" : "Flooring Area (sq ft):";
        lblFlooringSummaryHeading = new JLabel(flooringLabel);
        lblFlooringSummaryHeading.setFont(new Font("SansSerif", Font.BOLD, 14));
        
        lblTotalFlooringCost = new JLabel("$0.00");
        lblTotalFlooringCost.setFont(new Font("SansSerif", Font.PLAIN, 14));

        String baseboardLabel = isMetric() ? "Baseboard & Trim (m):" : "Baseboard & Trim (ft):";
        lblBaseboardSummaryHeading = new JLabel(baseboardLabel);
        lblBaseboardSummaryHeading.setFont(new Font("SansSerif", Font.BOLD, 14));
        
        lblTotalBaseboardCost = new JLabel("$0.00");
        lblTotalBaseboardCost.setFont(new Font("SansSerif", Font.PLAIN, 14));

        JLabel lblFurnitureHeading = new JLabel("Furniture & Fixtures:");
        lblFurnitureHeading.setFont(new Font("SansSerif", Font.BOLD, 14));
        lblTotalFurnitureCost = new JLabel("$0.00");
        lblTotalFurnitureCost.setFont(new Font("SansSerif", Font.PLAIN, 14));

        JLabel lblBudgetHeading = new JLabel("TOTAL ESTIMATED BUDGET:");
        lblBudgetHeading.setFont(new Font("SansSerif", Font.BOLD, 16));
        lblBudgetHeading.setForeground(new Color(15, 23, 42));

        lblTotalProjectBudget = new JLabel("$0.00");
        lblTotalProjectBudget.setFont(new Font("SansSerif", Font.BOLD, 22));
        lblTotalProjectBudget.setForeground(new Color(21, 128, 61)); // Forest Green

        breakdownCard.add(lblPaintSummaryHeading);
        breakdownCard.add(lblTotalPaintCost);
        breakdownCard.add(lblFlooringSummaryHeading);
        breakdownCard.add(lblTotalFlooringCost);
        breakdownCard.add(lblBaseboardSummaryHeading);
        breakdownCard.add(lblTotalBaseboardCost);
        breakdownCard.add(lblFurnitureHeading);
        breakdownCard.add(lblTotalFurnitureCost);
        breakdownCard.add(lblBudgetHeading);
        breakdownCard.add(lblTotalProjectBudget);

        panel.add(breakdownCard, BorderLayout.CENTER);

        // Right Side: Action Exporters
        JPanel actionsPanel = new JPanel(new GridLayout(3, 1, 10, 15));
        actionsPanel.setPreferredSize(new Dimension(280, 0));

        JButton btnHtml = new JButton("Export Beautiful HTML Report");
        btnHtml.setFont(new Font("SansSerif", Font.BOLD, 13));
        btnHtml.setBackground(new Color(5, 150, 105)); // Emerald Green
        btnHtml.setForeground(Color.WHITE);
        btnHtml.setFocusPainted(false);
        btnHtml.addActionListener(e -> exportReport("HTML"));

        JButton btnCsv = new JButton("Export CSV Spreadsheet");
        btnCsv.setFont(new Font("SansSerif", Font.BOLD, 13));
        btnCsv.setBackground(new Color(217, 119, 6)); // Amber
        btnCsv.setForeground(Color.WHITE);
        btnCsv.setFocusPainted(false);
        btnCsv.addActionListener(e -> exportReport("CSV"));

        JButton btnJson = new JButton("Export JSON Takeoff Data");
        btnJson.setFont(new Font("SansSerif", Font.BOLD, 13));
        btnJson.setBackground(new Color(79, 70, 229)); // Indigo
        btnJson.setForeground(Color.WHITE);
        btnJson.setFocusPainted(false);
        btnJson.addActionListener(e -> exportReport("JSON"));

        actionsPanel.add(btnHtml);
        actionsPanel.add(btnCsv);
        actionsPanel.add(btnJson);

        panel.add(actionsPanel, BorderLayout.EAST);
        return panel;
    }

    private void styleTable(JTable table) {
        table.setRowHeight(25);
        table.setFont(new Font("SansSerif", Font.PLAIN, 12));
        table.getTableHeader().setFont(new Font("SansSerif", Font.BOLD, 12));
        table.getTableHeader().setBackground(new Color(241, 245, 249));
        table.setGridColor(new Color(226, 232, 240));
        table.setSelectionBackground(new Color(219, 234, 254));
        table.setSelectionForeground(Color.BLACK);
    }

    /**
     * Extracts and calculates wall surface areas (deducting openings), room floor/trim details, and furniture.
     * All accumulations are stored internally in centimeters / square centimeters.
     */
    private void loadData() {
        wallsModel.setRowCount(0);
        roomsModel.setRowCount(0);
        furnitureModel.setRowCount(0);

        totalPaintAreaCm2 = 0;
        totalFlooringAreaCm2 = 0;
        totalBaseboardLengthCm = 0;
        totalFurnitureCostVal = 0;

        // 1. Walls Takeoff
        List<Wall> walls = new ArrayList<>(home.getWalls());
        List<HomePieceOfFurniture> furniture = new ArrayList<>(home.getFurniture());
        int wallCounter = 1;

        for (Wall wall : walls) {
            float lenCm = wall.getLength();
            float thicknessCm = wall.getThickness();
            float heightCm = wall.getHeight() != null ? wall.getHeight() : home.getWallHeight();

            double grossAreaCm2 = lenCm * heightCm; // One face surface area
            double deductionsCm2 = 0.0;

            // Detect doors/windows cutting through this wall
            float x1 = wall.getXStart();
            float y1 = wall.getYStart();
            float x2 = wall.getXEnd();
            float y2 = wall.getYEnd();
            float dx = x2 - x1;
            float dy = y2 - y1;
            double L2 = dx*dx + dy*dy;

            for (HomePieceOfFurniture f : furniture) {
                if (f.isDoorOrWindow() && f.isVisible()) {
                    // Check if on same level
                    if (wall.getLevel() != null && f.getLevel() != null && !wall.getLevel().equals(f.getLevel())) {
                        continue;
                    }

                    // Project center (xf, yf) on wall segment
                    float xf = f.getX();
                    float yf = f.getY();

                    if (L2 > 0) {
                        double u = ((xf - x1)*dx + (yf - y1)*dy) / L2;
                        if (u >= 0.0 && u <= 1.0) {
                            double px = x1 + u*dx;
                            double py = y1 + u*dy;
                            double dist = Math.sqrt((xf - px)*(xf - px) + (yf - py)*(yf - py));

                            // If distance to wall center line is less than half wall thickness + tolerance (12cm)
                            if (dist <= (thicknessCm / 2.0 + 12.0)) {
                                double widthCm = f.getWidth();
                                double heightFCm = f.getHeight();
                                deductionsCm2 += (widthCm * heightFCm);
                            }
                        }
                    }
                }
            }

            // A wall has two faces. Standard painting calculation is done per face. We sum both faces for double area.
            double netAreaCm2 = Math.max(0.0, grossAreaCm2 - deductionsCm2);
            totalPaintAreaCm2 += (netAreaCm2 * 2.0); // We double it for both faces!

            String levelName = wall.getLevel() != null ? wall.getLevel().getName() : "Base";
            
            // Format for display depending on metric or imperial setting
            String lenDisp = formatLength(lenCm);
            String thicknessDisp = formatThickness(thicknessCm);
            String heightDisp = formatLength(heightCm);
            String grossAreaDisp = String.format("%.2f", getAreaInUnit(grossAreaCm2));
            String deductionsDisp = String.format("%.2f", getAreaInUnit(deductionsCm2));
            String netAreaDisp = String.format("%.2f", getAreaInUnit(netAreaCm2));

            wallsModel.addRow(new Object[]{
                    "Wall " + (wallCounter++),
                    levelName,
                    lenDisp,
                    thicknessDisp,
                    heightDisp,
                    grossAreaDisp,
                    deductionsDisp,
                    netAreaDisp
            });
        }

        // 2. Rooms Takeoff
        List<Room> rooms = new ArrayList<>(home.getRooms());
        for (Room room : rooms) {
            double areaCm2 = room.getArea();
            totalFlooringAreaCm2 += areaCm2;

            // Room perimeter (baseboard trim)
            float perimeterCm = 0;
            float[][] pts = room.getPoints();
            if (pts.length > 1) {
                for (int i = 0; i < pts.length; i++) {
                    float[] p1 = pts[i];
                    float[] p2 = pts[(i + 1) % pts.length];
                    perimeterCm += Math.sqrt((p2[0]-p1[0])*(p2[0]-p1[0]) + (p2[1]-p1[1])*(p2[1]-p1[1]));
                }
            }
            totalBaseboardLengthCm += perimeterCm;

            String levelName = room.getLevel() != null ? room.getLevel().getName() : "Base";
            
            String areaDisp = String.format("%.2f", getAreaInUnit(areaCm2));
            String perimeterDisp = isMetric() ? String.format("%.2f", perimeterCm / 100.0) : formatLength(perimeterCm);

            roomsModel.addRow(new Object[]{
                    room.getName() != null && !room.getName().trim().isEmpty() ? room.getName() : "Unnamed Room",
                    levelName,
                    areaDisp,
                    perimeterDisp
            });
        }

        // 3. Furniture Takeoff
        Map<String, FurnitureGroup> groupedFurniture = new LinkedHashMap<>();
        for (HomePieceOfFurniture f : furniture) {
            if (!f.isDoorOrWindow() && f.isVisible()) {
                String name = f.getName();
                String catalogId = f.getCatalogId() != null ? f.getCatalogId() : "Custom";
                BigDecimal price = f.getPrice() != null ? f.getPrice() : BigDecimal.ZERO;

                String key = name + "||" + catalogId;
                if (!groupedFurniture.containsKey(key)) {
                    groupedFurniture.put(key, new FurnitureGroup(name, catalogId, price));
                } else {
                    groupedFurniture.get(key).increment();
                }
            }
        }

        for (FurnitureGroup group : groupedFurniture.values()) {
            double totalGroupCost = group.unitPrice.doubleValue() * group.quantity;
            totalFurnitureCostVal += totalGroupCost;

            furnitureModel.addRow(new Object[]{
                    group.name,
                    group.catalogId,
                    dfMoney.format(group.unitPrice),
                    group.quantity,
                    dfMoney.format(totalGroupCost)
            });
        }

        recalculateEstimates();
    }

    private void updateFurnitureCostsFromTable() {
        totalFurnitureCostVal = 0;
        for (int i = 0; i < furnitureModel.getRowCount(); i++) {
            try {
                String priceStr = furnitureModel.getValueAt(i, 2).toString().replace("$", "").trim();
                double unitPrice = Double.parseDouble(priceStr);
                int qty = Integer.parseInt(furnitureModel.getValueAt(i, 3).toString());
                double total = unitPrice * qty;
                furnitureModel.setValueAt(dfMoney.format(total), i, 4);
                totalFurnitureCostVal += total;
            } catch (Exception ex) {
                // Ignore parsing errors
            }
        }
    }

    private void recalculateEstimates() {
        // Read user rates safely
        try {
            paintRate = Double.parseDouble(txtPaintRate.getText().trim());
        } catch (Exception e) {}
        try {
            flooringRate = Double.parseDouble(txtFlooringRate.getText().trim());
        } catch (Exception e) {}
        try {
            baseboardRate = Double.parseDouble(txtBaseboardRate.getText().trim());
        } catch (Exception e) {}

        // Convert accumulated totals to pricing units
        double paintAreaUnit = getAreaInUnit(totalPaintAreaCm2);
        double flooringAreaUnit = getAreaInUnit(totalFlooringAreaCm2);
        double baseboardLengthUnit = isMetric() ? (totalBaseboardLengthCm / 100.0) : (totalBaseboardLengthCm / 30.48);

        double paintCost = paintAreaUnit * paintRate;
        double flooringCost = flooringAreaUnit * flooringRate;
        double baseboardCost = baseboardLengthUnit * baseboardRate;
        double grandTotal = paintCost + flooringCost + baseboardCost + totalFurnitureCostVal;

        // Update Labels
        lblTotalPaintCost.setText("Paint Cost: " + dfMoney.format(paintCost));
        lblTotalFlooringCost.setText("Flooring Cost: " + dfMoney.format(flooringCost));
        lblTotalBaseboardCost.setText("Baseboard Cost: " + dfMoney.format(baseboardCost));
        lblTotalFurnitureCost.setText("Total Furniture Cost: " + dfMoney.format(totalFurnitureCostVal));
        lblTotalProjectBudget.setText(dfMoney.format(grandTotal));
    }

    private void exportReport(String format) {
        JFileChooser fileChooser = new JFileChooser();
        fileChooser.setDialogTitle("Export Takeoff & Cost Estimate");
        String extension = format.toLowerCase();
        fileChooser.setSelectedFile(new File(home.getName() != null ? home.getName() + "_takeoff." + extension : "home_takeoff." + extension));

        int result = fileChooser.showSaveDialog(this);
        if (result == JFileChooser.APPROVE_OPTION) {
            File targetFile = fileChooser.getSelectedFile();
            try {
                if (format.equals("HTML")) {
                    writeHtmlReport(targetFile);
                } else if (format.equals("CSV")) {
                    writeCsvReport(targetFile);
                } else if (format.equals("JSON")) {
                    writeJsonReport(targetFile);
                }
                JOptionPane.showMessageDialog(this, format + " Report successfully exported to:\n" + targetFile.getAbsolutePath(), "Export Success", JOptionPane.INFORMATION_MESSAGE);
            } catch (Exception e) {
                JOptionPane.showMessageDialog(this, "Error exporting file:\n" + e.getMessage(), "Export Error", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void writeHtmlReport(File file) throws IOException {
        BufferedWriter writer = new BufferedWriter(new FileWriter(file));
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm");
        String currentDateStr = sdf.format(new Date());

        double paintAreaUnit = getAreaInUnit(totalPaintAreaCm2);
        double flooringAreaUnit = getAreaInUnit(totalFlooringAreaCm2);
        double baseboardLengthUnit = isMetric() ? (totalBaseboardLengthCm / 100.0) : (totalBaseboardLengthCm / 30.48);

        double paintCost = paintAreaUnit * paintRate;
        double flooringCost = flooringAreaUnit * flooringRate;
        double baseboardCost = baseboardLengthUnit * baseboardRate;
        double grandTotal = paintCost + flooringCost + baseboardCost + totalFurnitureCostVal;

        String areaUnitLabel = isMetric() ? "m²" : "sq ft";
        String lenUnitLabel = isMetric() ? "m" : "ft";

        writer.write("<!DOCTYPE html>\n<html>\n<head>\n");
        writer.write("<meta charset=\"utf-8\">\n<title>Material Takeoff & Cost Estimate - " + (home.getName() != null ? home.getName() : "Sweet Home 3D Plan") + "</title>\n");
        writer.write("<link href=\"https://fonts.googleapis.com/css2?family=Inter:wght@300;400;500;600;700&display=swap\" rel=\"stylesheet\">\n");
        writer.write("<style>\n");
        writer.write("  :root {\n");
        writer.write("    --primary-navy: #0f172a;\n");
        writer.write("    --brand-blue: #2563eb;\n");
        writer.write("    --brand-green: #16a34a;\n");
        writer.write("    --bg-slate: #f8fafc;\n");
        writer.write("    --text-dark: #334155;\n");
        writer.write("  }\n");
        writer.write("  body { font-family: 'Inter', sans-serif; background-color: var(--bg-slate); color: var(--text-dark); margin: 0; padding: 40px; }\n");
        writer.write("  .container { max-width: 1100px; margin: 0 auto; background: white; border-radius: 12px; box-shadow: 0 10px 15px -3px rgba(0,0,0,0.05); padding: 40px; }\n");
        writer.write("  .header { display: flex; justify-content: space-between; align-items: center; border-bottom: 2px solid #f1f5f9; padding-bottom: 30px; margin-bottom: 30px; }\n");
        writer.write("  .header-left h1 { margin: 0 0 5px 0; font-size: 28px; color: var(--primary-navy); }\n");
        writer.write("  .header-left p { margin: 0; font-size: 14px; color: #64748b; }\n");
        writer.write("  .header-right { text-align: right; }\n");
        writer.write("  .header-right .date { font-size: 13px; color: #94a3b8; }\n");
        writer.write("  .cards { display: grid; grid-template-columns: repeat(4, 1fr); gap: 20px; margin-bottom: 40px; }\n");
        writer.write("  .card { background: var(--bg-slate); border: 1px solid #e2e8f0; border-radius: 10px; padding: 20px; text-align: center; }\n");
        writer.write("  .card h3 { margin: 0 0 10px 0; font-size: 13px; text-transform: uppercase; color: #64748b; letter-spacing: 0.05em; }\n");
        writer.write("  .card .val { font-size: 22px; font-weight: 700; color: var(--primary-navy); }\n");
        writer.write("  .card.highlight { background: #f0fdf4; border-color: #bbf7d0; }\n");
        writer.write("  .card.highlight .val { color: var(--brand-green); font-size: 26px; }\n");
        writer.write("  h2 { font-size: 20px; color: var(--primary-navy); border-left: 4px solid var(--brand-blue); padding-left: 10px; margin: 40px 0 20px 0; }\n");
        writer.write("  table { width: 100%; border-collapse: collapse; margin-bottom: 30px; }\n");
        writer.write("  th, td { padding: 12px 16px; text-align: left; border-bottom: 1px solid #e2e8f0; }\n");
        writer.write("  th { background-color: var(--bg-slate); font-weight: 600; color: #475569; }\n");
        writer.write("  tr:hover { background-color: #fafafa; }\n");
        writer.write("  .footer { text-align: center; font-size: 12px; color: #94a3b8; margin-top: 50px; border-top: 1px solid #f1f5f9; padding-top: 20px; }\n");
        writer.write("</style>\n</head>\n<body>\n");

        writer.write("<div class=\"container\">\n");
        writer.write("  <div class=\"header\">\n");
        writer.write("    <div class=\"header-left\">\n");
        writer.write("      <h1>Material Takeoff &amp; Budget Estimate</h1>\n");
        writer.write("      <p>Project: " + (home.getName() != null ? home.getName() : "Sweet Home 3D Plan") + " (" + (isMetric() ? "Metric" : "Imperial") + ")</p>\n");
        writer.write("    </div>\n");
        writer.write("    <div class=\"header-right\">\n");
        writer.write("      <p class=\"date\">Generated: " + currentDateStr + "</p>\n");
        writer.write("    </div>\n");
        writer.write("  </div>\n");

        writer.write("  <div class=\"cards\">\n");
        writer.write("    <div class=\"card highlight\">\n");
        writer.write("      <h3>Estimated Budget</h3>\n");
        writer.write("      <div class=\"val\">" + dfMoney.format(grandTotal) + "</div>\n");
        writer.write("    </div>\n");
        writer.write("    <div class=\"card\">\n");
        writer.write("      <h3>Net Paint Wall Area</h3>\n");
        writer.write("      <div class=\"val\">" + String.format("%.2f %s", paintAreaUnit / 2.0, areaUnitLabel) + "</div>\n");
        writer.write("    </div>\n");
        writer.write("    <div class=\"card\">\n");
        writer.write("      <h3>Flooring Area</h3>\n");
        writer.write("      <div class=\"val\">" + String.format("%.2f %s", flooringAreaUnit, areaUnitLabel) + "</div>\n");
        writer.write("    </div>\n");
        writer.write("    <div class=\"card\">\n");
        writer.write("      <h3>Trim Length</h3>\n");
        writer.write("      <div class=\"val\">" + String.format("%.2f %s", baseboardLengthUnit, lenUnitLabel) + "</div>\n");
        writer.write("    </div>\n");
        writer.write("  </div>\n");

        // Cost Summary Table
        writer.write("  <h2>Cost Breakdown Summary</h2>\n");
        writer.write("  <table>\n");
        writer.write("    <thead>\n");
        writer.write("      <tr><th>Category</th><th>Quantity / Area</th><th>Estimated Rate</th><th>Sub-Total</th></tr>\n");
        writer.write("    </thead>\n");
        writer.write("    <tbody>\n");
        writer.write("      <tr><td>Wall Painting / Drywall (both sides)</td><td>" + String.format("%.2f %s", paintAreaUnit, areaUnitLabel) + "</td><td>" + dfMoney.format(paintRate) + " / " + areaUnitLabel + "</td><td>" + dfMoney.format(paintCost) + "</td></tr>\n");
        writer.write("      <tr><td>Flooring Installation</td><td>" + String.format("%.2f %s", flooringAreaUnit, areaUnitLabel) + "</td><td>" + dfMoney.format(flooringRate) + " / " + areaUnitLabel + "</td><td>" + dfMoney.format(flooringCost) + "</td></tr>\n");
        writer.write("      <tr><td>Baseboard Trim / Moldings</td><td>" + String.format("%.2f %s", baseboardLengthUnit, lenUnitLabel) + "</td><td>" + dfMoney.format(baseboardRate) + " / " + lenUnitLabel + "</td><td>" + dfMoney.format(baseboardCost) + "</td></tr>\n");
        writer.write("      <tr><td>Furniture &amp; Equipment Takeoff</td><td>-</td><td>Grouped Items</td><td>" + dfMoney.format(totalFurnitureCostVal) + "</td></tr>\n");
        writer.write("      <tr style=\"font-weight: bold; background: #fafafa;\"><td>Total Project Budget</td><td>-</td><td>-</td><td>" + dfMoney.format(grandTotal) + "</td></tr>\n");
        writer.write("    </tbody>\n");
        writer.write("  </table>\n");

        // Walls Details Table
        writer.write("  <h2>Wall Dimensions &amp; Deduction Details</h2>\n");
        writer.write("  <table>\n");
        writer.write("    <thead>\n");
        writer.write("      <tr>");
        for (int c = 0; c < wallsModel.getColumnCount(); c++) {
            writer.write("<th>" + wallsModel.getColumnName(c) + "</th>");
        }
        writer.write("</tr>\n");
        writer.write("    </thead>\n");
        writer.write("    <tbody>\n");
        for (int i = 0; i < wallsModel.getRowCount(); i++) {
            writer.write("      <tr>");
            for (int j = 0; j < wallsModel.getColumnCount(); j++) {
                writer.write("<td>" + wallsModel.getValueAt(i, j) + "</td>");
            }
            writer.write("</tr>\n");
        }
        writer.write("    </tbody>\n");
        writer.write("  </table>\n");

        // Rooms Details Table
        writer.write("  <h2>Room Dimensions</h2>\n");
        writer.write("  <table>\n");
        writer.write("    <thead>\n");
        writer.write("      <tr>");
        for (int c = 0; c < roomsModel.getColumnCount(); c++) {
            writer.write("<th>" + roomsModel.getColumnName(c) + "</th>");
        }
        writer.write("</tr>\n");
        writer.write("    </thead>\n");
        writer.write("    <tbody>\n");
        for (int i = 0; i < roomsModel.getRowCount(); i++) {
            writer.write("      <tr>");
            for (int j = 0; j < roomsModel.getColumnCount(); j++) {
                writer.write("<td>" + roomsModel.getValueAt(i, j) + "</td>");
            }
            writer.write("</tr>\n");
        }
        writer.write("    </tbody>\n");
        writer.write("  </table>\n");

        // Furniture Details Table
        writer.write("  <h2>Furniture Items</h2>\n");
        writer.write("  <table>\n");
        writer.write("    <thead>\n");
        writer.write("      <tr><th>Item Name</th><th>Catalog ID</th><th>Unit Price</th><th>Quantity</th><th>Total Cost</th></tr>\n");
        writer.write("    </thead>\n");
        writer.write("    <tbody>\n");
        for (int i = 0; i < furnitureModel.getRowCount(); i++) {
            writer.write("      <tr>");
            for (int j = 0; j < furnitureModel.getColumnCount(); j++) {
                writer.write("<td>" + furnitureModel.getValueAt(i, j) + "</td>");
            }
            writer.write("</tr>\n");
        }
        writer.write("    </tbody>\n");
        writer.write("  </table>\n");

        writer.write("  <div class=\"footer\">\n");
        writer.write("    <p>Generated by Sweet Home 3D Takeoff &amp; Cost Estimator Plugin &copy; 2026 Antigravity</p>\n");
        writer.write("  </div>\n");

        writer.write("</div>\n");
        writer.write("</body>\n</html>\n");
        writer.close();
    }

    private void writeCsvReport(File file) throws IOException {
        BufferedWriter writer = new BufferedWriter(new FileWriter(file));

        double paintAreaUnit = getAreaInUnit(totalPaintAreaCm2);
        double flooringAreaUnit = getAreaInUnit(totalFlooringAreaCm2);
        double baseboardLengthUnit = isMetric() ? (totalBaseboardLengthCm / 100.0) : (totalBaseboardLengthCm / 30.48);

        double paintCost = paintAreaUnit * paintRate;
        double flooringCost = flooringAreaUnit * flooringRate;
        double baseboardCost = baseboardLengthUnit * baseboardRate;
        double grandTotal = paintCost + flooringCost + baseboardCost + totalFurnitureCostVal;

        String areaUnitLabel = isMetric() ? "m²" : "sq ft";
        String lenUnitLabel = isMetric() ? "m" : "ft";

        writer.write("Sweet Home 3D Material Takeoff & Budget Estimate Report\n");
        writer.write("Plan Name," + (home.getName() != null ? home.getName() : "Sweet Home 3D Plan") + "\n");
        writer.write("Measurement System," + (isMetric() ? "Metric" : "Imperial") + "\n\n");

        writer.write("SUMMARY COSTS\n");
        writer.write("Category,Quantity / Area,Rate,Sub-Total\n");
        writer.write("Wall Paint / Drywall (both sides)," + paintAreaUnit + " " + areaUnitLabel + "," + paintRate + " /" + areaUnitLabel + "," + paintCost + "\n");
        writer.write("Flooring," + flooringAreaUnit + " " + areaUnitLabel + "," + flooringRate + " /" + areaUnitLabel + "," + flooringCost + "\n");
        writer.write("Baseboard Trim," + baseboardLengthUnit + " " + lenUnitLabel + "," + baseboardRate + " /" + lenUnitLabel + "," + baseboardCost + "\n");
        writer.write("Furniture & Fixtures,,," + totalFurnitureCostVal + "\n");
        writer.write("GRAND TOTAL BUDGET,,," + grandTotal + "\n\n");

        // Walls Section
        writer.write("WALL DETAILED TAKEOFF\n");
        for (int c = 0; c < wallsModel.getColumnCount(); c++) {
            writer.write(wallsModel.getColumnName(c) + (c == wallsModel.getColumnCount() - 1 ? "" : ","));
        }
        writer.write("\n");
        for (int i = 0; i < wallsModel.getRowCount(); i++) {
            for (int j = 0; j < wallsModel.getColumnCount(); j++) {
                writer.write(csvEscape(wallsModel.getValueAt(i, j).toString()) + (j == wallsModel.getColumnCount() - 1 ? "" : ","));
            }
            writer.write("\n");
        }
        writer.write("\n");

        // Rooms Section
        writer.write("ROOM DETAILED TAKEOFF\n");
        for (int c = 0; c < roomsModel.getColumnCount(); c++) {
            writer.write(roomsModel.getColumnName(c) + (c == roomsModel.getColumnCount() - 1 ? "" : ","));
        }
        writer.write("\n");
        for (int i = 0; i < roomsModel.getRowCount(); i++) {
            for (int j = 0; j < roomsModel.getColumnCount(); j++) {
                writer.write(csvEscape(roomsModel.getValueAt(i, j).toString()) + (j == roomsModel.getColumnCount() - 1 ? "" : ","));
            }
            writer.write("\n");
        }
        writer.write("\n");

        // Furniture Section
        writer.write("FURNITURE & ITEMS TAKEOFF\n");
        writer.write("Item Name,Catalog ID,Unit Price,Quantity,Total Cost\n");
        for (int i = 0; i < furnitureModel.getRowCount(); i++) {
            for (int j = 0; j < furnitureModel.getColumnCount(); j++) {
                writer.write(csvEscape(furnitureModel.getValueAt(i, j).toString()) + (j == furnitureModel.getColumnCount() - 1 ? "" : ","));
            }
            writer.write("\n");
        }

        writer.close();
    }

    private void writeJsonReport(File file) throws IOException {
        BufferedWriter writer = new BufferedWriter(new FileWriter(file));

        double paintAreaUnit = getAreaInUnit(totalPaintAreaCm2);
        double flooringAreaUnit = getAreaInUnit(totalFlooringAreaCm2);
        double baseboardLengthUnit = isMetric() ? (totalBaseboardLengthCm / 100.0) : (totalBaseboardLengthCm / 30.48);

        double paintCost = paintAreaUnit * paintRate;
        double flooringCost = flooringAreaUnit * flooringRate;
        double baseboardCost = baseboardLengthUnit * baseboardRate;
        double grandTotal = paintCost + flooringCost + baseboardCost + totalFurnitureCostVal;

        writer.write("{\n");
        writer.write("  \"projectName\": \"" + (home.getName() != null ? jsonEscape(home.getName()) : "Sweet Home 3D Plan") + "\",\n");
        writer.write("  \"date\": \"" + new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()) + "\",\n");
        writer.write("  \"unitSystem\": \"" + (isMetric() ? "metric" : "imperial") + "\",\n");
        writer.write("  \"rates\": {\n");
        writer.write("    \"paintRate\": " + paintRate + ",\n");
        writer.write("    \"flooringRate\": " + flooringRate + ",\n");
        writer.write("    \"baseboardRate\": " + baseboardRate + "\n");
        writer.write("  },\n");
        writer.write("  \"summary\": {\n");
        writer.write("    \"paintAreaUnit\": " + paintAreaUnit + ",\n");
        writer.write("    \"paintCost\": " + paintCost + ",\n");
        writer.write("    \"flooringAreaUnit\": " + flooringAreaUnit + ",\n");
        writer.write("    \"flooringCost\": " + flooringCost + ",\n");
        writer.write("    \"baseboardLengthUnit\": " + baseboardLengthUnit + ",\n");
        writer.write("    \"baseboardCost\": " + baseboardCost + ",\n");
        writer.write("    \"furnitureCost\": " + totalFurnitureCostVal + ",\n");
        writer.write("    \"totalProjectBudget\": " + grandTotal + "\n");
        writer.write("  },\n");

        // Walls list
        writer.write("  \"walls\": [\n");
        for (int i = 0; i < wallsModel.getRowCount(); i++) {
            writer.write("    {\n");
            writer.write("      \"wallId\": \"" + jsonEscape(wallsModel.getValueAt(i, 0).toString()) + "\",\n");
            writer.write("      \"level\": \"" + jsonEscape(wallsModel.getValueAt(i, 1).toString()) + "\",\n");
            writer.write("      \"lengthDisp\": \"" + jsonEscape(wallsModel.getValueAt(i, 2).toString()) + "\",\n");
            writer.write("      \"thicknessDisp\": \"" + jsonEscape(wallsModel.getValueAt(i, 3).toString()) + "\",\n");
            writer.write("      \"heightDisp\": \"" + jsonEscape(wallsModel.getValueAt(i, 4).toString()) + "\",\n");
            writer.write("      \"grossAreaVal\": " + parseDoubleSafely(wallsModel.getValueAt(i, 5)) + ",\n");
            writer.write("      \"deductionsVal\": " + parseDoubleSafely(wallsModel.getValueAt(i, 6)) + ",\n");
            writer.write("      \"netAreaVal\": " + parseDoubleSafely(wallsModel.getValueAt(i, 7)) + "\n");
            writer.write("    }" + (i == wallsModel.getRowCount() - 1 ? "" : ",") + "\n");
        }
        writer.write("  ],\n");

        // Rooms list
        writer.write("  \"rooms\": [\n");
        for (int i = 0; i < roomsModel.getRowCount(); i++) {
            writer.write("    {\n");
            writer.write("      \"roomName\": \"" + jsonEscape(roomsModel.getValueAt(i, 0).toString()) + "\",\n");
            writer.write("      \"level\": \"" + jsonEscape(roomsModel.getValueAt(i, 1).toString()) + "\",\n");
            writer.write("      \"floorAreaVal\": " + parseDoubleSafely(roomsModel.getValueAt(i, 2)) + ",\n");
            writer.write("      \"perimeterDisp\": \"" + jsonEscape(roomsModel.getValueAt(i, 3).toString()) + "\"\n");
            writer.write("    }" + (i == roomsModel.getRowCount() - 1 ? "" : ",") + "\n");
        }
        writer.write("  ],\n");

        // Furniture list
        writer.write("  \"furniture\": [\n");
        for (int i = 0; i < furnitureModel.getRowCount(); i++) {
            writer.write("    {\n");
            writer.write("      \"itemName\": \"" + jsonEscape(furnitureModel.getValueAt(i, 0).toString()) + "\",\n");
            writer.write("      \"catalogId\": \"" + jsonEscape(furnitureModel.getValueAt(i, 1).toString()) + "\",\n");
            writer.write("      \"unitPrice\": " + parseDoubleSafely(furnitureModel.getValueAt(i, 2)) + ",\n");
            writer.write("      \"quantity\": " + furnitureModel.getValueAt(i, 3) + ",\n");
            writer.write("      \"totalCost\": " + parseDoubleSafely(furnitureModel.getValueAt(i, 4)) + "\n");
            writer.write("    }" + (i == furnitureModel.getRowCount() - 1 ? "" : ",") + "\n");
        }
        writer.write("  ]\n");

        writer.write("}\n");
        writer.close();
    }

    private String csvEscape(String s) {
        if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    private String jsonEscape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private double parseDoubleSafely(Object val) {
        if (val == null) return 0;
        try {
            String str = val.toString().replaceAll("[^\\d\\.-]", "").trim();
            return Double.parseDouble(str);
        } catch (Exception e) {
            return 0;
        }
    }

    // Listener for live updates of rates
    private class RateChangeListener implements DocumentListener {
        @Override
        public void insertUpdate(DocumentEvent e) { recalculateEstimates(); }
        @Override
        public void removeUpdate(DocumentEvent e) { recalculateEstimates(); }
        @Override
        public void changedUpdate(DocumentEvent e) { recalculateEstimates(); }
    }

    // Helper class for grouping furniture items
    private static class FurnitureGroup {
        final String name;
        final String catalogId;
        BigDecimal unitPrice;
        int quantity;

        FurnitureGroup(String name, String catalogId, BigDecimal unitPrice) {
            this.name = name;
            this.catalogId = catalogId;
            this.unitPrice = unitPrice;
            this.quantity = 1;
        }

        void increment() {
            this.quantity++;
        }
    }
}
