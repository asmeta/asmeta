package org.asmeta.visualdesigner.views;

import java.util.ArrayList;
import java.util.EventObject;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

import org.asmeta.visualdesigner.editparts.AsmEditPartFactory;
import org.asmeta.visualdesigner.editparts.RuleNodeEditPart;
import org.asmeta.visualdesigner.editparts.StartNodeEditPart;
import org.asmeta.visualdesigner.editparts.TransitionEditPart;
import org.asmeta.visualdesigner.factories.RuleCreationFactory;
import org.asmeta.visualdesigner.factories.TransitionCreationFactory;
import org.asmeta.visualdesigner.model.DiagramModel;
import org.asmeta.visualdesigner.model.DomainSignature;
import org.asmeta.visualdesigner.model.FunctionSignature;
import org.asmeta.visualdesigner.model.RuleNode;
import org.asmeta.visualdesigner.model.RuleType;
import org.asmeta.visualdesigner.model.RuleParameter;
import org.eclipse.gef.DefaultEditDomain;
import org.eclipse.gef.EditPart;
import org.eclipse.gef.RequestConstants;
import org.eclipse.gef.commands.Command;
import org.eclipse.gef.commands.CompoundCommand;
import org.eclipse.gef.editparts.ScalableFreeformRootEditPart;
import org.eclipse.gef.palette.CombinedTemplateCreationEntry;
import org.eclipse.gef.palette.ConnectionCreationToolEntry;
import org.eclipse.gef.palette.PaletteDrawer;
import org.eclipse.gef.palette.PaletteGroup;
import org.eclipse.gef.palette.PaletteRoot;
import org.eclipse.gef.palette.SelectionToolEntry;
import org.eclipse.gef.requests.GroupRequest;
import org.eclipse.gef.ui.palette.PaletteViewer;
import org.eclipse.gef.ui.parts.ScrollingGraphicalViewer;
import org.eclipse.jface.viewers.ArrayContentProvider;
import org.eclipse.jface.viewers.CellEditor;
import org.eclipse.jface.viewers.DialogCellEditor;
import org.eclipse.jface.viewers.ColumnLabelProvider;
import org.eclipse.jface.viewers.ComboBoxCellEditor;
import org.eclipse.jface.viewers.EditingSupport;
import org.eclipse.jface.viewers.ISelection;
import org.eclipse.jface.viewers.IStructuredSelection;
import org.eclipse.jface.viewers.SelectionChangedEvent;
import org.eclipse.jface.viewers.TableViewer;
import org.eclipse.jface.viewers.TableViewerColumn;
import org.eclipse.jface.viewers.TextCellEditor;
import org.eclipse.swt.SWT;
import org.eclipse.swt.custom.CTabFolder;
import org.eclipse.swt.custom.CTabItem;
import org.eclipse.swt.custom.SashForm;
import org.eclipse.swt.custom.ScrolledComposite;
import org.eclipse.swt.custom.StackLayout;
import org.eclipse.swt.custom.StyledText;
import org.eclipse.swt.events.DisposeEvent;
import org.eclipse.swt.events.DisposeListener;
import org.eclipse.swt.events.KeyAdapter;
import org.eclipse.swt.events.KeyEvent;
import org.eclipse.swt.events.ModifyEvent;
import org.eclipse.swt.events.ModifyListener;
import org.eclipse.swt.events.MouseAdapter;
import org.eclipse.swt.events.MouseEvent;
import org.eclipse.swt.events.SelectionAdapter;
import org.eclipse.swt.events.SelectionEvent;
import org.eclipse.jface.layout.TableColumnLayout;
import org.eclipse.swt.layout.FillLayout;
import org.eclipse.swt.layout.GridData;
import org.eclipse.swt.layout.GridLayout;
import org.eclipse.swt.widgets.Button;
import org.eclipse.swt.widgets.Control;
import org.eclipse.swt.widgets.Composite;
import org.eclipse.swt.widgets.Label;
import org.eclipse.swt.widgets.Shell;
import org.eclipse.swt.widgets.Table;
import org.eclipse.swt.widgets.Text;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

import org.eclipse.core.resources.IFile;
import org.eclipse.core.runtime.CoreException;
import org.eclipse.core.runtime.IProgressMonitor;
import org.eclipse.gef.commands.CommandStackListener;
import org.eclipse.jface.dialogs.MessageDialog;
import org.eclipse.ui.IEditorInput;
import org.eclipse.ui.IEditorSite;
import org.eclipse.ui.IFileEditorInput;
import org.eclipse.ui.PartInitException;
import org.eclipse.ui.dialogs.SaveAsDialog;
import org.eclipse.ui.part.EditorPart;
import org.eclipse.ui.part.FileEditorInput;

import org.eclipse.jface.viewers.ColumnWeightData;
import java.io.IOException;
import org.eclipse.jface.dialogs.InputDialog;
import org.eclipse.jface.window.Window;
import org.asmeta.visualdesigner.persistence.DiagramModelJson;
import org.asmeta.visualdesigner.model.StartNode;
import org.asmeta.visualdesigner.export.AsmExportException;
import org.asmeta.visualdesigner.export.AsmModelExporter;
import org.asmeta.visualdesigner.validation.AsmParserValidator;
import org.asmeta.visualdesigner.validation.AsmValidationException;
import org.asmeta.visualdesigner.export.RuleSourceRange;
import org.asmeta.visualdesigner.commands.SetTransitionLabelCommand;
import org.asmeta.visualdesigner.model.Transition;



/*
 * Main view: here manage the panels and interactions to create the different rules and transitions.
 * Also to modify the information.
 */




public class GefDesignEditor extends EditorPart {

	public static final String ID = "org.asmeta.visualdesigner.views.GefDesignEditor";

    private static final String MAIN_DIAGRAM_NAME = "main";
    
    private IFile modelFile;

    private DefaultEditDomain editDomain;
    private PaletteViewer paletteViewer;
    private SashForm rightSash;
    private Composite bottomPanel;
    private StackLayout bottomStack;

    private ScrolledComposite propertiesScroll;
    private Composite propertiesPanel;
    private Composite definitionsPanel;
    private Button definitionsButton;

    private Label selectedTitle;

    private Text nameText;
    private Label typeValueLabel;

    private Label initializationLabel;
    private Text initializationText;

    private Label openInitializationLabel;
    private Button openInitializationButton;

    private StartNode selectedStartNode;
    
    private Label conditionLabel;
    private Text conditionText;

    private Label chooseLabel;
    private Text chooseText;

    private Label assignmentLabel;
    private Text assignmentText;

    private Label calledRuleLabel;
    private Text calledRuleText;

    private Label openCalledRuleLabel;
    private Button openCalledRuleButton;

    private Label parametersLabel;
    private Text parametersText;
    
    private Label forallLabel;
    private Text forallText;
    
    private Label letExpressionLabel;
    private Text letExpressionText;
    
    private Label caseValueLabel;
    private Text caseValueText;

    private Transition selectedTransition;

    private StyledText asmetaCodeText;

    private RuleNode selectedRule;
    private boolean updatingPropertiesPanel = false;
    private RuleNodeEditPart parserErrorEditPart;
    
    private TableViewer domainViewer;
    private TableViewer functionViewer;
    private Composite ruleParametersPanel;
    private TableViewer ruleParametersViewer;
    
    private CTabFolder diagramTabs;
    
    private boolean modelDirty;
    
    
    
    
  
    

    private final Map<String, DiagramModel> diagramsByName = new LinkedHashMap<>();
    private final Map<String, DiagramPage> openPagesByName = new LinkedHashMap<>();

    private DiagramPage activePage;
    
    private final DiagramModelJson diagramModelJson = new DiagramModelJson();

    private static class DiagramPage {
        private final String name;
        private DiagramModel model;
        private final ScrollingGraphicalViewer viewer;
        private final CTabItem tabItem;

        private DiagramPage(String name, DiagramModel model, ScrollingGraphicalViewer viewer, CTabItem tabItem) {
            this.name = name;
            this.model = model;
            this.viewer = viewer;
            this.tabItem = tabItem;
        }
    }

    @Override
    public void init(IEditorSite site, IEditorInput input) throws PartInitException {
        if (input instanceof IFileEditorInput) {
            setSite(site);
            setInput(input);

            modelFile = ((IFileEditorInput) input).getFile();
            setPartName(modelFile.getName());

            loadEditorInput();
        } else {
            throw new PartInitException("ASM Designer can only open workspace files.");
        }
    }

    private void loadEditorInput() throws PartInitException {
        try (InputStream input = modelFile.getContents()) {
            Map<String, DiagramModel> loadedDiagrams = diagramModelJson.load(input);
            diagramsByName.clear();
            diagramsByName.putAll(loadedDiagrams);
        } catch (CoreException | IOException exception) {
            throw new PartInitException("Could not open the ASM design file.",exception);
        }
    }
    
    @Override
    public void createPartControl(Composite parent) {
        SashForm sash = new SashForm(parent, SWT.HORIZONTAL);

        editDomain = new DefaultEditDomain(this);

        editDomain.getCommandStack().addCommandStackListener(
                new CommandStackListener() {
                	@Override
                	public void commandStackChanged(EventObject event) {
                	    clearParserErrorHighlight();
                	    refreshSelectedTransitionProperties();
                	    firePropertyChange(PROP_DIRTY);
                	}
                }
        );

        Composite palettePanel = new Composite(sash, SWT.NONE);
        palettePanel.setLayout(new GridLayout(1, false));

        paletteViewer = new PaletteViewer();
        paletteViewer.createControl(palettePanel);
        paletteViewer.getControl().setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));
        paletteViewer.setPaletteRoot(createPaletteRoot());

        definitionsButton = new Button(palettePanel, SWT.PUSH);
        definitionsButton.setText("Definitions");
        definitionsButton.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        definitionsButton.addSelectionListener(new SelectionAdapter() {
            @Override
            public void widgetSelected(SelectionEvent event) {
                toggleDefinitionsPanel();
            }
        });
        
        Button checkParserButton = new Button(palettePanel, SWT.PUSH);
        checkParserButton.setText("Check parser");
        checkParserButton.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        checkParserButton.addSelectionListener(new SelectionAdapter() {
                    @Override
                    public void widgetSelected(SelectionEvent event) {
                        checkParser();
                    }
                }
        );
        
        
        rightSash = new SashForm(sash, SWT.VERTICAL);

        diagramTabs = new CTabFolder(rightSash, SWT.BORDER);
        diagramTabs.setSimple(false);

        bottomPanel = new Composite(rightSash, SWT.NONE);
        bottomStack = new StackLayout();
        bottomPanel.setLayout(bottomStack);

        createPropertiesPanel(bottomPanel);
        bottomStack.topControl = propertiesScroll;

        rightSash.setWeights(new int[] { 75, 25 });
        sash.setWeights(new int[] { 15, 85 });

        editDomain.setPaletteViewer(paletteViewer);

        diagramTabs.addSelectionListener(new SelectionAdapter() {
            @Override
            public void widgetSelected(SelectionEvent event) {
                CTabItem selectedItem = diagramTabs.getSelection();

                if (selectedItem != null) {
                    activePage = (DiagramPage) selectedItem.getData();
                    selectedRule = null;
                    showNoSelection();
                }
            }
        });

        createDiagramTab(MAIN_DIAGRAM_NAME);
        editDomain.getCommandStack().markSaveLocation();
    }
    
    
    private void checkParser() {
        clearParserErrorHighlight();

        AsmModelExporter exporter = new AsmModelExporter();
        try {
            String asmName = "ParserCheck";

            String asmCode = exporter.export(asmName, diagramsByName);

            if (exporter.hasIncompleteModel()) {
                MessageDialog.openWarning(getSite().getShell(),
                        "Incomplete ASM model",
                        "The model contains incomplete elements.\n\n"
                                + "The parser check cannot be performed "
                                + "until those elements are completed."
                );

                return;
            }

            new AsmParserValidator().validate(asmName, asmCode);

            MessageDialog.openInformation(getSite().getShell(),
                    "ASM parser check",
                    "The current model was accepted "
                            + "by the ASMETA parser."
            );

        } catch (AsmExportException exception) {
            MessageDialog.openError(getSite().getShell(),
                    "ASM parser check",
                    "Could not generate the ASM specification.\n\n"
                            + getValidationErrorMessage(exception)
            );

        } catch (AsmValidationException exception) {
            highlightParserError(exporter, exception);

            MessageDialog.openError(getSite().getShell(),
                    "ASM parser check",
                    "The current model was not accepted "
                            + "by the ASMETA parser.\n\n"
                            + getValidationErrorMessage(exception)
            );
        }
    }

    private void highlightParserError(AsmModelExporter exporter, AsmValidationException exception) {
        if (!exception.hasLocation()) {
            return;
        }

        RuleSourceRange sourceRange = exporter.findRuleAtLine(exception.getLine());

        if (sourceRange == null) {
            return;
        }

        openDiagramTab(sourceRange.getDiagramName());

        DiagramPage page = openPagesByName.get(sourceRange.getDiagramName());

        if (page == null) {
            return;
        }

        Object editPart = page.viewer.getEditPartRegistry().get(sourceRange.getRule());

        if (editPart instanceof RuleNodeEditPart) {
            parserErrorEditPart = (RuleNodeEditPart) editPart;

            parserErrorEditPart.setParserError(true);

            page.viewer.select(parserErrorEditPart);

            page.viewer.reveal(parserErrorEditPart);
        }
    }

    private void clearParserErrorHighlight() {
        if (parserErrorEditPart != null) {
            parserErrorEditPart.setParserError(false);
            parserErrorEditPart = null;
        }
    }
    
    private String getValidationErrorMessage(Throwable throwable) {
        String message = "Unknown error.";

        if (throwable != null && throwable.getMessage() != null && !throwable.getMessage().isBlank()) {

            message = throwable.getMessage();
        }

        return message;
    }
    
    @Override
    public void doSave(IProgressMonitor monitor) {
        try {
            ByteArrayOutputStream output =new ByteArrayOutputStream();
            diagramModelJson.save(diagramsByName, output);

            ByteArrayInputStream input = new ByteArrayInputStream(output.toByteArray());
            modelFile.setContents(input, true, false, monitor);
            markModelSaved();
        } catch (CoreException | IOException exception) {
            MessageDialog.openError(getSite().getShell(), "ASM Designer", "Could not save the ASM design.\n\n" + exception.getMessage());
        }
    }

    @Override
    public boolean isDirty() {
        boolean commandStackDirty = false;

        if (editDomain != null) {
            commandStackDirty = editDomain.getCommandStack().isDirty();
        }
        return modelDirty || commandStackDirty;
    }
    
    @Override
    public void doSaveAs() {
        SaveAsDialog dialog = new SaveAsDialog(getSite().getShell());

        dialog.setOriginalFile(modelFile);
        dialog.open();

        if (dialog.getResult() != null) {
            IFile newFile = modelFile.getWorkspace().getRoot().getFile(dialog.getResult());

            try {
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                diagramModelJson.save(diagramsByName,output);

                ByteArrayInputStream input = new ByteArrayInputStream(output.toByteArray());

                if (newFile.exists()) {
                    newFile.setContents(input, true, false,null);
                } else {
                    newFile.create(input, true, null);
                }

                modelFile = newFile;
                setInput(new FileEditorInput(newFile));
                setPartName(newFile.getName());

                markModelSaved();

                firePropertyChange(PROP_INPUT);
                firePropertyChange(PROP_TITLE);
                
            } catch (CoreException | IOException exception) {
                MessageDialog.openError(getSite().getShell(), "ASM Designer", "Could not save the ASM design.\n\n" + exception.getMessage());
            }
        }
    }

    @Override
    public boolean isSaveAsAllowed() {
        return true;
    }
    
    
    private void markModelDirty() {
        clearParserErrorHighlight();

        if (!modelDirty) {
            modelDirty = true;
            firePropertyChange(PROP_DIRTY);
        }
    }

    private void markModelSaved() {
        modelDirty = false;
        editDomain.getCommandStack().markSaveLocation();
        firePropertyChange(PROP_DIRTY);
    }
    
    
    
//revisar panel.
    private void toggleDefinitionsPanel() {
        if (definitionsPanel != null && !definitionsPanel.isDisposed()
                && bottomStack.topControl == definitionsPanel) {
            closeDefinitionsPanel();
        } else {
            openDefinitionsPanel();
        }
    }

    private void openDefinitionsPanel() {
    	if (definitionsPanel == null || definitionsPanel.isDisposed()) {
            definitionsPanel = createDefinitionsPanel(bottomPanel);
        }

        refreshDefinitionViewers();
        bottomStack.topControl = definitionsPanel;
        rightSash.setWeights(new int[] { 65, 35 });
        definitionsButton.setText("Hide definitions");
        bottomPanel.layout(true, true);
        rightSash.layout(true, true);
    }

    private void closeDefinitionsPanel() {
        if (propertiesScroll != null && !propertiesScroll.isDisposed()) {
            bottomStack.topControl = propertiesScroll;
            rightSash.setWeights(new int[] { 75, 25 });
            definitionsButton.setText("Definitions");
            refreshPropertiesPanelLayout();
            bottomPanel.layout(true, true);
            rightSash.layout(true, true);
        }
    }

    private void refreshDefinitionViewers() {
        if (domainViewer != null && !domainViewer.getTable().isDisposed()) {
            domainViewer.refresh();
        }

        if (functionViewer != null && !functionViewer.getTable().isDisposed()) {
            functionViewer.refresh();
        }
    }

    private Composite createDefinitionsPanel(Composite parent) {
        Composite panel = new Composite(parent, SWT.BORDER);
        panel.setLayout(new GridLayout(1, false));

        Composite header = new Composite(panel, SWT.NONE);
        header.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        header.setLayout(new GridLayout(2, false));

        Label title = new Label(header, SWT.NONE);
        title.setText("Definitions - global model signature");
        title.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        Button closeButton = new Button(header, SWT.PUSH);
        closeButton.setText("Close");
        closeButton.addSelectionListener(new SelectionAdapter() {
            @Override
            public void widgetSelected(SelectionEvent event) {
                closeDefinitionsPanel();
            }
        });

        Composite signatures = createSignaturesPanel(panel);
        signatures.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

        return panel;
    }

    private DiagramPage createDiagramTab(String diagramName) {
        DiagramModel diagramModel = diagramsByName.computeIfAbsent(diagramName, this::createInitialModel);

        Composite tabComposite = new Composite(diagramTabs, SWT.NONE);
        tabComposite.setLayout(new FillLayout());

        ScrollingGraphicalViewer pageViewer = new ScrollingGraphicalViewer();
        pageViewer.createControl(tabComposite);

        pageViewer.setRootEditPart(new ScalableFreeformRootEditPart());
        pageViewer.setEditPartFactory(new AsmEditPartFactory());
        pageViewer.setContents(diagramModel);
        pageViewer.addSelectionChangedListener(this::handleSelectionChanged);

        pageViewer.getControl().addMouseListener(new MouseAdapter() {
            @Override
            public void mouseDoubleClick(MouseEvent event) {
                handleDoubleClickOnViewer(pageViewer);
            }
        });

        installKeyboardShortcuts(pageViewer);
        editDomain.addViewer(pageViewer);

        int tabStyle = MAIN_DIAGRAM_NAME.equals(diagramName) ? SWT.NONE : SWT.CLOSE;

        CTabItem tabItem = new CTabItem(diagramTabs, tabStyle);
        tabItem.setText(diagramName);
        tabItem.setControl(tabComposite);

        DiagramPage page = new DiagramPage(diagramName, diagramModel, pageViewer, tabItem);

        tabItem.setData(page);
        tabItem.addDisposeListener(new DisposeListener() {
            @Override
            public void widgetDisposed(DisposeEvent event) {
                openPagesByName.remove(diagramName);

                if (activePage == page) {
                    CTabItem selectedItem = diagramTabs.getSelection();

                    if (selectedItem != null) {
                        activePage = (DiagramPage) selectedItem.getData();
                    } else {
                        activePage = openPagesByName.get(MAIN_DIAGRAM_NAME);
                    }

                    showNoSelection();
                }
            }
        });

        openPagesByName.put(diagramName, page);

        diagramTabs.setSelection(tabItem);
        activePage = page;
        pageViewer.getControl().setFocus();

        return page;
    }

    private void openDiagramTab(String diagramName) {
        String normalizedName = normalizeDiagramName(diagramName);

        if (!normalizedName.isEmpty()) {
            DiagramPage existingPage = openPagesByName.get(normalizedName);

            if (existingPage != null && !existingPage.tabItem.isDisposed()) {
                diagramTabs.setSelection(existingPage.tabItem);
                activePage = existingPage;
                existingPage.viewer.getControl().setFocus();
                showNoSelection();
            } else {
                createDiagramTab(normalizedName);
            }
        }
    }

    private String normalizeDiagramName(String diagramName) {
        String normalizedName = "";

        if (diagramName != null) {
            normalizedName = diagramName.trim();
        }

        return normalizedName;
    }

    private void handleDoubleClickOnViewer(ScrollingGraphicalViewer sourceViewer) {
        RuleNode rule = getSingleSelectedRule(sourceViewer);

        if (!canOpenCalledRule(rule) && selectedRule != null) {
            rule = selectedRule;
        }

        if (canOpenCalledRule(rule)) {
            openDiagramTab(rule.getCalledRuleName());
        }
    }

    private RuleNode getSingleSelectedRule(ScrollingGraphicalViewer sourceViewer) {
        RuleNode rule = null;

        if (sourceViewer != null) {
            List<?> selectedEditParts = sourceViewer.getSelectedEditParts();

            if (selectedEditParts != null && selectedEditParts.size() == 1) {
                Object selected = selectedEditParts.get(0);
                if (selected instanceof EditPart) {
                    Object selectedModel = ((EditPart) selected).getModel();
                    if (selectedModel instanceof RuleNode) {
                        rule = (RuleNode) selectedModel;
                    }
                }
            }
        }

        return rule;
    }

    private ScrollingGraphicalViewer getCurrentViewer() {
        return activePage != null ? activePage.viewer : null;
    }

    private DiagramModel getCurrentModel() {
        return activePage != null ? activePage.model : null;
    }

    private DiagramModel getMainModel() {
        return diagramsByName.computeIfAbsent(MAIN_DIAGRAM_NAME, this::createInitialModel);
    }

    private void refreshCurrentViewer() {
        ScrollingGraphicalViewer currentViewer = getCurrentViewer();
        DiagramModel currentModel = getCurrentModel();
        if (currentViewer != null && currentModel != null) {
            currentViewer.setContents(currentModel);
        }
    }
    


    private void createAsmetaCodePanel(Composite parent) {
        Composite panel = new Composite(parent, SWT.BORDER);
        panel.setLayout(new GridLayout(1, false));

        Label title = new Label(panel, SWT.NONE);
        title.setText("ASMETA code section");

        asmetaCodeText = new StyledText(panel, SWT.MULTI | SWT.V_SCROLL | SWT.H_SCROLL | SWT.BORDER);
        asmetaCodeText.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

        String initialText ="signature:\n" + "\n" + "domains:\n" + "\n" + "properties:\n";
        asmetaCodeText.setText(initialText);
        DiagramModel mainModel = getMainModel();
        mainModel.setAsmetaCode(initialText);

        asmetaCodeText.addModifyListener(e -> {
            mainModel.setAsmetaCode(asmetaCodeText.getText());
        });
    }

    private PaletteRoot createPaletteRoot() {
        PaletteRoot root = new PaletteRoot();

        PaletteGroup tools = new PaletteGroup("Tools");

        SelectionToolEntry selectionTool = new SelectionToolEntry();
        tools.add(selectionTool);
        root.setDefaultEntry(selectionTool);

        PaletteDrawer rulesDrawer = new PaletteDrawer("Rules");

        rulesDrawer.add(new CombinedTemplateCreationEntry(
                "SWITCH Rule",
                "Select a case by expression value",
                RuleType.SWITCH,
                new RuleCreationFactory(RuleType.SWITCH, "SWITCH Rule"),
                null,
                null
        ));
        
        rulesDrawer.add(new CombinedTemplateCreationEntry(
                "Conditional Rule",
                "Create a conditional rule",
                RuleType.CONDITIONAL,
                new RuleCreationFactory(RuleType.CONDITIONAL, "Conditional Rule"),
                null,
                null
        ));

        rulesDrawer.add(new CombinedTemplateCreationEntry(
                "CHOOSE Rule",
                "Create a choose rule",
                RuleType.CHOOSE,
                new RuleCreationFactory(RuleType.CHOOSE, "CHOOSE Rule"),
                null,
                null
        ));

        rulesDrawer.add(new CombinedTemplateCreationEntry(
                "CALL Rule",
                "Create a call rule",
                RuleType.CALL,
                new RuleCreationFactory(RuleType.CALL, "CALL Rule"),
                null,
                null
        ));

        rulesDrawer.add(new CombinedTemplateCreationEntry(
                "SEQ Rule",
                "Create a sequential rule",
                RuleType.SEQ,
                new RuleCreationFactory(RuleType.SEQ, "SEQ Rule"),
                null,
                null
        ));

        rulesDrawer.add(new CombinedTemplateCreationEntry(
                "PAR Rule",
                "Create a parallel rule",
                RuleType.PAR,
                new RuleCreationFactory(RuleType.PAR, "PAR Rule"),
                null,
                null
        ));

        rulesDrawer.add(new CombinedTemplateCreationEntry(
                "UPDATE Rule",
                "Create an update rule",
                RuleType.UPDATE,
                new RuleCreationFactory(RuleType.UPDATE, "UPDATE Rule"),
                null,
                null
        ));

        rulesDrawer.add(new CombinedTemplateCreationEntry(
                "FORALL Rule",
                "Create a forall rule",
                RuleType.FORALL,
                new RuleCreationFactory(RuleType.FORALL, "FORALL Rule"),
                null,
                null
        ));
        
        rulesDrawer.add(new CombinedTemplateCreationEntry(
                "LET Rule",
                "Create a let rule",
                RuleType.LET,
                new RuleCreationFactory(RuleType.LET, "LET Rule"),
                null,
                null
        ));

        rulesDrawer.add(new CombinedTemplateCreationEntry(
                "SKIP Rule",
                "Create a skip rule",
                RuleType.SKIP,
                new RuleCreationFactory(RuleType.SKIP, "SKIP Rule"),
                null,
                null
        ));

        rulesDrawer.add(new CombinedTemplateCreationEntry(
                "Unknown Rule",
                "Create an unknown rule",
                RuleType.UNKNOWN,
                new RuleCreationFactory(RuleType.UNKNOWN, "Rule"),
                null,
                null
        ));

        PaletteDrawer transitionsDrawer = new PaletteDrawer("Transitions");

        transitionsDrawer.add(new ConnectionCreationToolEntry(
                "Transition",
                "Create a transition between rules",
                new TransitionCreationFactory(),
                null,
                null
        ));

        root.add(tools);
        root.add(rulesDrawer);
        root.add(transitionsDrawer);

        return root;
    }

    private DiagramModel createInitialModel(String diagramName) {
        DiagramModel diagram = new DiagramModel();

        if (MAIN_DIAGRAM_NAME.equals(diagramName)) {
            // EXAMPLE FOR TABLE DOMAIN AND FUNCTION. DELETE AFTER MEETING.
            diagram.getDomains().add(new DomainSignature("Coin", "enum", false, "HALF, ONE"));
            diagram.getDomains().add(new DomainSignature("NumberOfSlot", "subsetof Integer", false, "1:20"));
            diagram.getDomains().add(new DomainSignature("Student", "abstract", true, "s1, s2"));
            diagram.getFunctions().add(new FunctionSignature("x", "monitored", "", "Boolean", ""));
            diagram.getFunctions().add(new FunctionSignature("max", "static", "Prod(Integer, Integer)", "Integer", "max(x in Integer, y in Integer) = if x > y then x else y endif"));
            diagram.getFunctions().add(new FunctionSignature( "temperature", "controlled", "", "Real", "temperature = 10.4"));
        }
        return diagram;
    }

    @Override
    public void setFocus() {
        ScrollingGraphicalViewer currentViewer = getCurrentViewer();
        if (currentViewer != null) {
            currentViewer.getControl().setFocus();
        }
    }

    private void installKeyboardShortcuts(ScrollingGraphicalViewer pageViewer) {
        pageViewer.getControl().addKeyListener(new KeyAdapter() {

            @Override
            public void keyPressed(KeyEvent event) {
                boolean deletePressed = event.keyCode == SWT.DEL || event.keyCode == SWT.BS;
                boolean modifierPressed = (event.stateMask & SWT.MOD1) != 0;
                char key = Character.toLowerCase(event.character);

                if (deletePressed) {
                    deleteSelection(pageViewer);
                    event.doit = false;
                } else if (modifierPressed && key == 'z') {
                    if (editDomain.getCommandStack().canUndo()) {
                        editDomain.getCommandStack().undo();
                    }

                    event.doit = false;
                } else if (modifierPressed && key == 'y') {
                    if (editDomain.getCommandStack().canRedo()) {
                        editDomain.getCommandStack().redo();
                    }

                    event.doit = false;
                }
            }
        });
    }

    private void deleteSelection(ScrollingGraphicalViewer sourceViewer) {
        if (sourceViewer != null) {
            List<?> selectedParts = sourceViewer.getSelectedEditParts();

            if (selectedParts != null && !selectedParts.isEmpty()) {
                CompoundCommand compound = new CompoundCommand("Delete selected rules");

                for (Object selected : selectedParts) {
                    if (selected instanceof EditPart) {
                        EditPart editPart = (EditPart) selected;

                        GroupRequest deleteRequest = new GroupRequest(RequestConstants.REQ_DELETE);
                        Command command = editPart.getCommand(deleteRequest);

                        if (command != null && command.canExecute()) {
                            compound.add(command);
                        }
                    }
                }

                if (!compound.isEmpty() && compound.canExecute()) {
                    editDomain.getCommandStack().execute(compound);
                }
            }
        }
    }

    private Composite createPropertiesPanel(Composite parent) {
        propertiesScroll = new ScrolledComposite(parent, SWT.V_SCROLL | SWT.H_SCROLL | SWT.BORDER);
        propertiesScroll.setExpandHorizontal(true);
        propertiesScroll.setExpandVertical(true);

        Composite panel = new Composite(propertiesScroll, SWT.NONE);
        panel.setLayout(new GridLayout(2, false));
        propertiesPanel = panel;
        propertiesScroll.setContent(panel);

        selectedTitle = new Label(panel, SWT.NONE);
        selectedTitle.setText("No selection");
        selectedTitle.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1));

        createSeparator(panel);

        createLabel(panel, "Name:");
        nameText = createText(panel);

        createLabel(panel, "Type:");
        typeValueLabel = new Label(panel, SWT.NONE);
        typeValueLabel.setText("-");
        typeValueLabel.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

        initializationLabel = createLabel(
                panel,
                "Initialization:"
        );

        initializationText = new Text(
                panel,
                SWT.BORDER | SWT.MULTI | SWT.WRAP | SWT.V_SCROLL
        );

        GridData initializationData =
                new GridData(SWT.FILL, SWT.CENTER, true, false);

        initializationData.heightHint = 45;
        initializationText.setLayoutData(initializationData);


        openInitializationLabel = createLabel(panel, "");

        openInitializationButton = new Button(panel, SWT.PUSH);
        openInitializationButton.setText("Open initialization editor");
        openInitializationButton.setLayoutData(
                new GridData(SWT.FILL, SWT.CENTER, true, false)
        );

        openInitializationButton.addSelectionListener(
                new SelectionAdapter() {
                    @Override
                    public void widgetSelected(SelectionEvent event) {
                        openInitializationEditor();
                    }
                }
        );
        
        ruleParametersPanel = createRuleParametersPanel(panel);
        
        conditionLabel = createLabel(panel, "Condition:");
        conditionText = createText(panel);
        
        caseValueLabel = createLabel(panel, "Case values:");
        caseValueText = createText(panel);
        caseValueText.setMessage("otherwise");
        caseValueText.setToolTipText("Separate case values with commas. Leave empty for the otherwise branch.");

        chooseLabel = createLabel(panel, "Choose:");
        chooseText = createText(panel);

        forallLabel = createLabel(panel, "Forall:");
        forallText = createText(panel);

        assignmentLabel = createLabel(panel, "Assignment:");
        assignmentText = createText(panel);

        calledRuleLabel = createLabel(panel, "Called rule:");
        calledRuleText = createText(panel);

        letExpressionLabel = createLabel(panel, "Bindings:");
        letExpressionText = createText(panel);
        
        openCalledRuleLabel = createLabel(panel, "");
        openCalledRuleButton = new Button(panel, SWT.PUSH);
        openCalledRuleButton.setText("Open rule model");
        openCalledRuleButton.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        openCalledRuleButton.setEnabled(false);
        openCalledRuleButton.addSelectionListener(
                new SelectionAdapter() {
                    @Override
                    public void widgetSelected(SelectionEvent event) {
                        if (canOpenCalledRule(selectedRule)) {
                            openDiagramTab(
                                    selectedRule.getCalledRuleName()
                            );
                        }
                    }
                }
        );

        parametersLabel = createLabel(panel, "Arguments:");
        parametersText = createText(panel);

        installPropertyModifyListeners();

        setRuleFieldsEnabled(false);
        refreshPropertiesPanelLayout();
        setRuleParametersVisible(false);

        return propertiesScroll;
    }
    
    private void setInitializationFieldsVisible(boolean visible) {
        setFieldVisible(
                initializationLabel,
                initializationText,
                visible
        );

        setFieldVisible(
                openInitializationLabel,
                openInitializationButton,
                visible
        );

        initializationText.setEnabled(visible);
        openInitializationButton.setEnabled(visible);
    }

    private void refreshPropertiesPanelLayout() {
        boolean panelExists = propertiesPanel != null && !propertiesPanel.isDisposed();
        boolean scrollExists = propertiesScroll != null && !propertiesScroll.isDisposed();

        if (panelExists) {
            propertiesPanel.layout(true, true);
        }

        if (panelExists && scrollExists) {
            propertiesScroll.setMinSize(propertiesPanel.computeSize(SWT.DEFAULT, SWT.DEFAULT));
            propertiesScroll.layout(true, true);
        }
    }
    
    private Composite createRuleParametersPanel(Composite parent) {
        Composite container = new Composite(parent, SWT.NONE);

        container.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, false, 2, 1));
        container.setLayout(new GridLayout(1, false));

        Label title = new Label(container, SWT.NONE);
        title.setText("Rule parameters");

        Composite buttons = new Composite(container, SWT.NONE);
        buttons.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        buttons.setLayout(new GridLayout(2, false));
        Button addButton = new Button(buttons, SWT.PUSH);
        addButton.setText("+ Parameter");
        Button deleteButton = new Button(buttons, SWT.PUSH);
        deleteButton.setText("Delete");

        ruleParametersViewer = createTableViewer(container);

        GridData tableData = (GridData) ruleParametersViewer.getTable().getLayoutData();

        tableData.heightHint = 110;

        this.<RuleParameter>addColumn(ruleParametersViewer, "Parameter", 180,
                this::getRuleParameterDisplayName,
                new TextEditingSupport<>(
                        ruleParametersViewer,
                        RuleParameter::getName,
                        (parameter, value) -> {
                            parameter.setName(value);
                            markModelDirty();
                        }
                )
        );

        this.<RuleParameter>addColumn(
                ruleParametersViewer,
                "Domain",
                220,
                RuleParameter::getDomain,
                new TextEditingSupport<>(
                        ruleParametersViewer,
                        RuleParameter::getDomain,
                        (parameter, value) -> {
                            parameter.setDomain(value);
                            markModelDirty();
                        }
                )
        );

        ruleParametersViewer.setInput(List.of());

        addButton.addListener(SWT.Selection, event -> addRuleParameter());

        deleteButton.addListener(SWT.Selection, event -> deleteSelectedRuleParameters());

        return container;
    }
    
    
    private void addRuleParameter() {
        DiagramModel model = getSelectedAuxiliaryModel();
        if (model != null) {
            RuleParameter parameter = new RuleParameter(nextRuleParameterName(model), "Boolean");
            model.getRuleParameters().add(parameter);
            ruleParametersViewer.refresh();
            markModelDirty();
        }
    }

    private void deleteSelectedRuleParameters() {
        DiagramModel model = getSelectedAuxiliaryModel();

        boolean parameterRemoved = false;

        if (model != null) {
            IStructuredSelection selection = (IStructuredSelection) ruleParametersViewer.getSelection();

            for (Object selected : selection.toArray()) {
                if (model.getRuleParameters().remove(selected)) {
                    parameterRemoved = true;
                }
            }
        }

        if (parameterRemoved) {
            ruleParametersViewer.refresh();
            markModelDirty();
        }
    }

    private DiagramModel getSelectedAuxiliaryModel() {
        DiagramModel model = null;

        if (activePage != null && !MAIN_DIAGRAM_NAME.equals(activePage.name)) {
            model = activePage.model;
        }

        return model;
    }

    private String nextRuleParameterName(DiagramModel model) {
        int index = model.getRuleParameters().size() + 1;
        String candidate = "parameter" + index;
        while (containsRuleParameterName(model, candidate)) {
            index++;
            candidate = "parameter" + index;
        }

        return candidate;
    }

    private boolean containsRuleParameterName(DiagramModel model, String name) {
        boolean found = false;

        for (RuleParameter parameter : model.getRuleParameters()) {
            if (parameter.getName().equalsIgnoreCase(name)) {
                found = true;
            }
        }

        return found;
    }

    private String getRuleParameterDisplayName(RuleParameter parameter) {
        String name = safeText(parameter.getName());

        String displayName = "";

        if (!name.isEmpty()) {
            displayName = "$" + name;
        }

        return displayName;
    }
    
    private void setRuleParametersVisible(boolean visible) {
        setControlVisible(ruleParametersPanel, visible);
        if (visible && activePage != null) {
            ruleParametersViewer.setInput(activePage.model.getRuleParameters());
            ruleParametersViewer.refresh();
        } else {
            ruleParametersViewer.setInput(List.of());
        }

        refreshPropertiesPanelLayout();
    }

    private Label createLabel(Composite parent, String text) {
        Label label = new Label(parent, SWT.NONE);
        label.setText(text);
        label.setLayoutData(new GridData(SWT.LEFT, SWT.CENTER, false, false));
        return label;
    }

    private Text createText(Composite parent) {
        Text text = new Text(parent, SWT.BORDER);
        text.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        return text;
    }
    
    private void setFieldVisible(Control label, Control field, boolean visible) {
        setControlVisible(label, visible);
        setControlVisible(field, visible);
    }

    private void setControlVisible(Control control, boolean visible) {
        if (control != null && !control.isDisposed()) {
            control.setVisible(visible);
            Object layoutData = control.getLayoutData();
            if (layoutData instanceof GridData) {
                GridData gridData = (GridData) layoutData;
                gridData.exclude = !visible;
            }
        }
    }

    private void createSeparator(Composite parent) {
        Label separator = new Label(parent, SWT.SEPARATOR | SWT.HORIZONTAL);
        separator.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false, 2, 1));
    }

    private void installPropertyModifyListeners() {
        nameText.addModifyListener(new ModifyListener() {
            @Override
            public void modifyText(ModifyEvent event) {
                if (!updatingPropertiesPanel && selectedRule != null) {
                    selectedRule.setName(nameText.getText());
                    selectedTitle.setText("Rule: " + selectedRule.getName());
                    refreshPropertiesPanelLayout();
                    markModelDirty();
                }
            }
        });

        conditionText.addModifyListener(new ModifyListener() {

            @Override
            public void modifyText(ModifyEvent event) {
                if (!updatingPropertiesPanel && selectedRule != null) {
                    if (selectedRule.getType() == RuleType.SWITCH) {
                        selectedRule.setSwitchExpression(conditionText.getText());
                    } else {
                        selectedRule.setCondition(conditionText.getText());
                    }

                    markModelDirty();
                }
            }
        });
        
        caseValueText.addModifyListener(new ModifyListener() {

            @Override
            public void modifyText(ModifyEvent event) {
                if (!updatingPropertiesPanel && selectedTransition != null && selectedTransition.isSwitchBranch()) {

                    String newValue = caseValueText.getText();
                    String currentValue = safeText(selectedTransition.getLabel());

                    if (!currentValue.equals(newValue)) {
                        editDomain.getCommandStack().execute(new SetTransitionLabelCommand(selectedTransition, newValue));
                    }
                }
            }
        });
        
        assignmentText.addModifyListener(new ModifyListener() {
            @Override
            public void modifyText(ModifyEvent event) {
                if (!updatingPropertiesPanel && selectedRule != null) {
                    selectedRule.setAssignment(assignmentText.getText());
                    markModelDirty();
                }
            }
        });

        calledRuleText.addModifyListener(new ModifyListener() {
            @Override
            public void modifyText(ModifyEvent event) {
                if (!updatingPropertiesPanel && selectedRule != null) {
                    selectedRule.setCalledRuleName(calledRuleText.getText());
                    updateOpenCalledRuleButton();
                    markModelDirty();
                }
            }
        });

        parametersText.addModifyListener(new ModifyListener() {
            @Override
            public void modifyText(ModifyEvent event) {
                if (!updatingPropertiesPanel && selectedRule != null) {
                    selectedRule.setParameters(parametersText.getText());
                    markModelDirty();
                }
            }
        });
        
        chooseText.addModifyListener(new ModifyListener() {
            @Override
            public void modifyText(ModifyEvent event) {
                if (!updatingPropertiesPanel && selectedRule != null) {
                    selectedRule.setChoose(chooseText.getText());
                    markModelDirty();
                }
            }
        });
        
        forallText.addModifyListener(new ModifyListener() {
            @Override
            public void modifyText(ModifyEvent event) {
                if (!updatingPropertiesPanel && selectedRule != null) {
                    selectedRule.setForall(forallText.getText());
                    markModelDirty();
                }
            }
        });
        
        letExpressionText.addModifyListener(new ModifyListener() {
            @Override
            public void modifyText(ModifyEvent event) {
                if (!updatingPropertiesPanel && selectedRule != null) {
                    selectedRule.setLetExpression(letExpressionText.getText());
                    markModelDirty();
                }
            }
        });
        
        initializationText.addModifyListener(
                new ModifyListener() {
                    @Override
                    public void modifyText(ModifyEvent event) {
                        if (!updatingPropertiesPanel
                                && selectedStartNode != null) {

                            selectedStartNode.setInitialization(
                                    initializationText.getText()
                            );

                            markModelDirty();
                        }
                    }
                }
        );
        
    }

    private void openInitializationEditor() {
        if (selectedStartNode != null) {
            String currentValue =
                    safeText(selectedStartNode.getInitialization());

            Shell parentShell = getSite().getShell();

            Shell dialog = new Shell(
                    parentShell,
                    SWT.APPLICATION_MODAL
                            | SWT.DIALOG_TRIM
                            | SWT.RESIZE
            );

            dialog.setText("Default initialization");
            dialog.setLayout(new GridLayout(1, false));

            Label label = new Label(dialog, SWT.NONE);
            label.setText(
                    "Edit the default initialization:"
            );
            label.setLayoutData(
                    new GridData(
                            SWT.FILL,
                            SWT.CENTER,
                            true,
                            false
                    )
            );

            StyledText text = new StyledText(
                    dialog,
                    SWT.BORDER
                            | SWT.MULTI
                            | SWT.WRAP
                            | SWT.V_SCROLL
            );

            text.setText(currentValue);
            text.setLayoutData(
                    new GridData(
                            SWT.FILL,
                            SWT.FILL,
                            true,
                            true
                    )
            );

            Composite buttons =
                    new Composite(dialog, SWT.NONE);

            buttons.setLayoutData(
                    new GridData(
                            SWT.RIGHT,
                            SWT.CENTER,
                            true,
                            false
                    )
            );

            buttons.setLayout(new GridLayout(2, false));

            Button okButton =
                    new Button(buttons, SWT.PUSH);

            okButton.setText("OK");

            okButton.addSelectionListener(
                    new SelectionAdapter() {
                        @Override
                        public void widgetSelected(
                                SelectionEvent event
                        ) {
                            initializationText.setText(
                                    text.getText()
                            );

                            dialog.close();
                        }
                    }
            );

            Button cancelButton =
                    new Button(buttons, SWT.PUSH);

            cancelButton.setText("Cancel");

            cancelButton.addSelectionListener(
                    new SelectionAdapter() {
                        @Override
                        public void widgetSelected(
                                SelectionEvent event
                        ) {
                            dialog.close();
                        }
                    }
            );

            dialog.setDefaultButton(okButton);
            dialog.setSize(760, 420);
            dialog.open();

            while (!dialog.isDisposed()) {
                if (!parentShell
                        .getDisplay()
                        .readAndDispatch()) {

                    parentShell
                            .getDisplay()
                            .sleep();
                }
            }
        }
    }
    
    private void handleSelectionChanged(SelectionChangedEvent event) {
        ISelection selection = event.getSelection();

        if (selection instanceof IStructuredSelection) {
            IStructuredSelection structuredSelection = (IStructuredSelection) selection;

            if (!structuredSelection.isEmpty()) {
                Object selected = structuredSelection.getFirstElement();

                if (selected instanceof RuleNodeEditPart) {
                    RuleNodeEditPart rulePart = (RuleNodeEditPart) selected;
                    showRuleProperties(rulePart.getRuleNode());
                } else if (selected instanceof StartNodeEditPart) {
                    StartNodeEditPart startPart =
                            (StartNodeEditPart) selected;

                    StartNode startNode =
                            (StartNode) startPart.getModel();

                    showStartNodeProperties(startNode);
                } else if (selected instanceof TransitionEditPart) {
                    TransitionEditPart transitionPart = (TransitionEditPart) selected;

                    showTransitionProperties((Transition) transitionPart.getModel());
                } else {
                    showNoSelection();
                }
            } else {
                showNoSelection();
            }
        } else {
            showNoSelection();
        }
    }

    private void showRuleProperties(RuleNode rule) {
        selectedRule = rule;
        selectedStartNode = null;
        updatingPropertiesPanel = true;
        selectedTransition = null;
        selectedTitle.setText("Rule: " + safeText(rule.getName()));

        nameText.setText(safeText(rule.getName()));

        RuleType type = rule.getType();
        typeValueLabel.setText(type != null ? type.name() : "-");

        conditionText.setText(safeText(type == RuleType.SWITCH ? rule.getSwitchExpression() : rule.getCondition()));
        chooseText.setText(safeText(rule.getChoose()));
        forallText.setText(safeText(rule.getForall()));
        assignmentText.setText(safeText(rule.getAssignment()));
        calledRuleText.setText(safeText(rule.getCalledRuleName()));
        parametersText.setText(safeText(rule.getParameters()));
        letExpressionText.setText(safeText(rule.getLetExpression()));
        initializationText.setText("");
        setInitializationFieldsVisible(false);
        setRuleParametersVisible(false);
        
        setRuleFieldsEnabled(true);
        updateSemanticFieldsForType(type);

        updatingPropertiesPanel = false;
        refreshPropertiesPanelLayout();
    }

    private void showStartNodeProperties(StartNode startNode) {
        selectedRule = null;
        selectedStartNode = startNode;
        updatingPropertiesPanel = true;
        selectedTransition = null;

        selectedTitle.setText("Starting point");

        nameText.setText("Starting point");
        typeValueLabel.setText("INITIAL");

        conditionText.setText("");
        chooseText.setText("");
        forallText.setText("");
        assignmentText.setText("");
        calledRuleText.setText("");
        parametersText.setText("");
        letExpressionText.setText("");

        initializationText.setText(
                safeText(startNode.getInitialization())
        );

        setRuleFieldsEnabled(false);
        updateSemanticFieldsForType(null);

        boolean mainDiagram =
                activePage != null
                && MAIN_DIAGRAM_NAME.equals(activePage.name);

        setInitializationFieldsVisible(mainDiagram);

        setRuleParametersVisible(!mainDiagram);
        
        updatingPropertiesPanel = false;
        refreshPropertiesPanelLayout();
    }

    private void showTransitionProperties(Transition transition) {
        updatingPropertiesPanel = true;

        selectedRule = null;
        selectedStartNode = null;
        selectedTransition = transition;

        boolean switchBranch = transition.isSwitchBranch();

        selectedTitle.setText(switchBranch ? "Switch case" : "Transition");

        nameText.setText("");
        typeValueLabel.setText("TRANSITION");

        conditionText.setText("");
        chooseText.setText("");
        assignmentText.setText("");
        calledRuleText.setText("");
        parametersText.setText("");
        forallText.setText("");
        letExpressionText.setText("");
        initializationText.setText("");

        setInitializationFieldsVisible(false);
        setRuleParametersVisible(false);

        setRuleFieldsEnabled(false);
        updateSemanticFieldsForType(null);

        caseValueText.setText(switchBranch ? safeText(transition.getLabel()) : "");
        setFieldVisible(caseValueLabel, caseValueText, switchBranch);
        caseValueText.setEnabled(switchBranch);
        updatingPropertiesPanel = false;
        refreshPropertiesPanelLayout();
    }

    private void showNoSelection() {
        selectedRule = null;
        updatingPropertiesPanel = true;
        selectedStartNode = null;
        selectedTransition = null;

        selectedTitle.setText("No selection");

        nameText.setText("");
        typeValueLabel.setText("-");
        conditionText.setText("");
        chooseText.setText("");
        assignmentText.setText("");
        calledRuleText.setText("");
        parametersText.setText("");
        forallText.setText("");
        letExpressionText.setText("");
        initializationText.setText("");
        setInitializationFieldsVisible(false);
        setRuleParametersVisible(false);

        setRuleFieldsEnabled(false);
        updateSemanticFieldsForType(null);

        updatingPropertiesPanel = false;
        refreshPropertiesPanelLayout();
    }

    private void setRuleFieldsEnabled(boolean enabled) {
        nameText.setEnabled(enabled);
        conditionText.setEnabled(enabled);
        chooseText.setEnabled(enabled);
        forallText.setEnabled(enabled);
        assignmentText.setEnabled(enabled);
        calledRuleText.setEnabled(enabled);
        parametersText.setEnabled(enabled);
        letExpressionText.setEnabled(enabled);

        updateOpenCalledRuleButton();
    }

    private void updateSemanticFieldsForType(RuleType type) {
    	boolean isConditional = type == RuleType.CONDITIONAL || type == RuleType.SWITCH;
    	conditionLabel.setText(type == RuleType.SWITCH ? "Expression:" : "Condition:");
        boolean isChoose = type == RuleType.CHOOSE;
        boolean isForall = type == RuleType.FORALL;
        boolean isLet = type == RuleType.LET;
        boolean isUpdate = type == RuleType.UPDATE;
        boolean isCall = type == RuleType.CALL;

        setFieldVisible(caseValueLabel, caseValueText, false);
        caseValueText.setEnabled(false);
        setFieldVisible(conditionLabel, conditionText, isConditional);
        setFieldVisible(chooseLabel, chooseText, isChoose);
        setFieldVisible(forallLabel, forallText, isForall);
        setFieldVisible(letExpressionLabel, letExpressionText, isLet);
        setFieldVisible(assignmentLabel, assignmentText, isUpdate);
        setFieldVisible(calledRuleLabel, calledRuleText, isCall);
        setFieldVisible(openCalledRuleLabel, openCalledRuleButton, isCall);
        setFieldVisible(parametersLabel, parametersText, isCall);

        conditionText.setEnabled(isConditional);
        chooseText.setEnabled(isChoose);
        forallText.setEnabled(isForall);
        letExpressionText.setEnabled(isLet);
        assignmentText.setEnabled(isUpdate);
        calledRuleText.setEnabled(isCall);
        parametersText.setEnabled(isCall);

        updateOpenCalledRuleButton();
        refreshPropertiesPanelLayout();
    }

    private void updateOpenCalledRuleButton() {
        if (openCalledRuleButton != null && !openCalledRuleButton.isDisposed()) {
            openCalledRuleButton.setEnabled(canOpenCalledRule(selectedRule));
        }
    }

    private boolean canOpenCalledRule(RuleNode rule) {
        return rule != null && rule.getType() == RuleType.CALL && rule.getCalledRuleName() != null && !rule.getCalledRuleName().trim().isEmpty();
    }

    private String safeText(String value) {
        return value == null ? "" : value;
    }

    private static final String[] DOMAIN_TYPE_OPTIONS = {
            "abstract",
            "enum",
            "subsetof Integer",
            "subsetof Natural",
            "subsetof Real",
            "Prod(...)",
            "Powerset(...)"
    };

    private static final String[] YES_NO_OPTIONS = {
            "no",
            "yes"
    };

    private static final String[] FUNCTION_TYPE_OPTIONS = {
            "static",
            "monitored",
            "controlled",
            "derived",
            "out",
            "shared"
    };

    private void refreshSelectedTransitionProperties() {
        if (selectedTransition != null && selectedTransition.isSwitchBranch() && caseValueText != null && !caseValueText.isDisposed()) {

            String value = safeText(selectedTransition.getLabel());

            if (!caseValueText.getText().equals(value)) {
                boolean previousUpdating = updatingPropertiesPanel;
                updatingPropertiesPanel = true;

                try {
                    caseValueText.setText(value);
                } finally {
                    updatingPropertiesPanel = previousUpdating;
                }
            }
        }
    }
    
    private Composite createSignaturesPanel(Composite parent) {
        Composite panel = new Composite(parent, SWT.BORDER);
        panel.setLayout(new FillLayout());

        CTabFolder folder = new CTabFolder(panel, SWT.BORDER);
        folder.setSimple(false);

        CTabItem domainsTab = new CTabItem(folder, SWT.NONE);
        domainsTab.setText("Domains");
        domainsTab.setControl(createDomainsTab(folder));

        CTabItem functionsTab = new CTabItem(folder, SWT.NONE);
        functionsTab.setText("Functions");
        functionsTab.setControl(createFunctionsTab(folder));

        folder.setSelection(domainsTab);

        return panel;
    }

    private Composite createDomainsTab(Composite parent) {
        DiagramModel signatureModel = getMainModel();

        Composite container = new Composite(parent, SWT.NONE);
        container.setLayout(new GridLayout(1, false));

        Composite buttons = new Composite(container, SWT.NONE);
        buttons.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        buttons.setLayout(new GridLayout(3, false));

        Button addButton = new Button(buttons, SWT.PUSH);
        addButton.setText("+ Domain");
        
        Button addTypeButton = new Button(buttons, SWT.PUSH);
        addTypeButton.setText("+ Type");

        Button deleteButton = new Button(buttons, SWT.PUSH);
        deleteButton.setText("Delete");

        domainViewer = createTableViewer(container);

        this.<DomainSignature>addColumn(
                domainViewer,
                "Domain name",
                170,
                DomainSignature::getName,
                new TextEditingSupport<>(
                        domainViewer,
                        DomainSignature::getName,
                        (domain, value) -> {
                            domain.setName(value);
                            markModelDirty();
                            if (functionViewer != null) {
                                functionViewer.refresh();
                            }
                        }
                )
        );

        this.<DomainSignature>addColumn(
                domainViewer,
                "Type",
                160,
                DomainSignature::getType,
                new ComboEditingSupport<>(
                        domainViewer,
                        DomainSignature::getType,
                        (domain, value) -> {
                            domain.setType(value);
                            markModelDirty();
                        },
                        () -> getDomainTypeOptions()
                )
        );

        this.<DomainSignature>addColumn(
                domainViewer,
                "Dynamic?",
                100,
                domain -> domain.isDynamic() ? "yes" : "no",
                new ComboEditingSupport<>(
                        domainViewer,
                        domain -> ((DomainSignature) domain).isDynamic() ? "yes" : "no",
                        		(domain, value) -> {
                        		    ((DomainSignature) domain).setDynamic("yes".equals(value));
                        		    markModelDirty();
                        		},
                        () -> YES_NO_OPTIONS
                )
        );

        this.<DomainSignature>addColumn(
                domainViewer,
                "Values",
                220,
                DomainSignature::getValues,
                new TextEditingSupport<>(
                        domainViewer,
                        DomainSignature::getValues,
                        (domain, value) -> {
                            domain.setValues(value);
                            markModelDirty();
                        }
                )
        );

        domainViewer.setInput(signatureModel.getDomains());

        addButton.addListener(SWT.Selection, event -> {
            DomainSignature domain = new DomainSignature(
                    nextDomainName(),
                    "abstract",
                    false,
                    ""
            );

            signatureModel.getDomains().add(domain);
            domainViewer.refresh();
            markModelDirty();
        });

        addTypeButton.addListener(SWT.Selection, event -> {
            InputDialog dialog = new InputDialog(
                    getSite().getShell(),
                    "New domain type",
                    "Type name:",
                    "",
                    value -> validateNewDomainType(value)
            );

            if (dialog.open() == Window.OK) {
                String newType = dialog.getValue().trim();

                signatureModel.getCustomDomainTypes().add(newType);
                domainViewer.refresh();
                markModelDirty();
            }
        });
        
        deleteButton.addListener(SWT.Selection, event -> {
            IStructuredSelection selection =
                    (IStructuredSelection) domainViewer.getSelection();

            boolean domainRemoved = false;

            for (Object selected : selection.toArray()) {
                if (signatureModel.getDomains().remove(selected)) {
                    domainRemoved = true;
                }
            }

            if (domainRemoved) {
                domainViewer.refresh();

                if (functionViewer != null) {
                    functionViewer.refresh();
                }

                markModelDirty();
            }
        });

        return container;
    }
    
    private String validateNewDomainType(String value) {
        String error = null;
        String newType = value == null ? "" : value.trim();

        if (newType.isEmpty()) {
            error = "The type name cannot be empty.";
        } else {
            for (String type : getDomainTypeOptions()) {
                if (type.equalsIgnoreCase(newType)) {
                    error = "This type already exists.";
                }
            }
        }

        return error;
    }
    
    private String[] getDomainTypeOptions() {
        DiagramModel signatureModel = getMainModel();
        List<String> options = new ArrayList<>();

        for (String type : DOMAIN_TYPE_OPTIONS) {
            options.add(type);
        }

        for (String type : signatureModel.getCustomDomainTypes()) {
            if (type != null && !type.isBlank() && !containsIgnoreCase(options, type)) {
                options.add(type);
            }
        }

        return options.toArray(new String[0]);
    }

    private boolean containsIgnoreCase(List<String> values, String searchedValue) {
        boolean found = false;
        for (String value : values) {
            if (value.equalsIgnoreCase(searchedValue)) {
                found = true;
            }
        }
        return found;
    }

    private Composite createFunctionsTab(Composite parent) {
        DiagramModel signatureModel = getMainModel();

        Composite container = new Composite(parent, SWT.NONE);
        container.setLayout(new GridLayout(1, false));

        Composite buttons = new Composite(container, SWT.NONE);
        buttons.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));
        buttons.setLayout(new GridLayout(2, false));

        Button addButton = new Button(buttons, SWT.PUSH);
        addButton.setText("+ Function");

        Button deleteButton = new Button(buttons, SWT.PUSH);
        deleteButton.setText("Delete");

        Composite tableContainer = new Composite(container, SWT.NONE);
        tableContainer.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

        TableColumnLayout functionTableLayout = new TableColumnLayout();
        tableContainer.setLayout(functionTableLayout);

        functionViewer = createTableViewer(tableContainer);

        TableViewerColumn functionNameColumn = this.<FunctionSignature>addColumn(
                functionViewer,
                "Function name",
                170,
                FunctionSignature::getName,
                new TextEditingSupport<>(
                        functionViewer,
                        FunctionSignature::getName,
                        (function, value) -> {
                            function.setName(value);
                            markModelDirty();
                        }
                )
        );

        TableViewerColumn functionTypeColumn = this.<FunctionSignature>addColumn(
                functionViewer,
                "Type",
                140,
                FunctionSignature::getType,
                new ComboEditingSupport<>(
                        functionViewer,
                        FunctionSignature::getType,
                        (function, value) -> {
                            function.setType(value);
                            markModelDirty();
                        },
                        () -> FUNCTION_TYPE_OPTIONS
                )
        );

        TableViewerColumn functionDomainColumn = this.<FunctionSignature>addColumn(
                functionViewer,
                "Domain",
                190,
                FunctionSignature::getDomain,
                new TextEditingSupport<>(
                        functionViewer,
                        FunctionSignature::getDomain,
                        (function, value) -> {
                            function.setDomain(value);
                            markModelDirty();
                        }
                )
        );

        TableViewerColumn functionCodomainColumn = this.<FunctionSignature>addColumn(
                functionViewer,
                "Codomain",
                150,
                FunctionSignature::getCodomain,
                new ComboEditingSupport<>(
                        functionViewer,
                        FunctionSignature::getCodomain,
                        (function, value) -> {
                            function.setCodomain(value);
                            markModelDirty();
                        },
                        () -> getCodomainOptions()
                )
        );

        TableViewerColumn functionDefinitionColumn = this.<FunctionSignature>addColumn(
                functionViewer,
                "Values / definition / initialization",
                600,
                FunctionSignature::getDefinition,
                new MultilineTextEditingSupport<>(
                        functionViewer,
                        FunctionSignature::getDefinition,
                        (function, value) -> {
                            function.setDefinition(value);
                            markModelDirty();
                        },
                        "Function definition"
                )
        );

        functionTableLayout.setColumnData(functionNameColumn.getColumn(), new ColumnWeightData(16, 160, true));
        functionTableLayout.setColumnData(functionTypeColumn.getColumn(), new ColumnWeightData(12, 120, true));
        functionTableLayout.setColumnData(functionDomainColumn.getColumn(), new ColumnWeightData(18, 170, true));
        functionTableLayout.setColumnData(functionCodomainColumn.getColumn(), new ColumnWeightData(14, 140, true));
        functionTableLayout.setColumnData(functionDefinitionColumn.getColumn(), new ColumnWeightData(40, 450, true));

        functionViewer.setInput(signatureModel.getFunctions());

        addButton.addListener(SWT.Selection, event -> {
            FunctionSignature function = new FunctionSignature(
                    nextFunctionName(),
                    "controlled",
                    "",
                    "Boolean",
                    ""
            );

            signatureModel.getFunctions().add(function);
            functionViewer.refresh();
            markModelDirty();
        });

        deleteButton.addListener(SWT.Selection, event -> {
            IStructuredSelection selection =
                    (IStructuredSelection) functionViewer.getSelection();

            boolean functionRemoved = false;

            for (Object selected : selection.toArray()) {
                if (signatureModel.getFunctions().remove(selected)) {
                    functionRemoved = true;
                }
            }

            if (functionRemoved) {
                functionViewer.refresh();
                markModelDirty();
            }
        });

        return container;
    }

    private TableViewer createTableViewer(Composite parent) {
        TableViewer viewer = new TableViewer(parent, SWT.BORDER | SWT.FULL_SELECTION | SWT.MULTI | SWT.V_SCROLL | SWT.H_SCROLL);

        Table table = viewer.getTable();
        table.setHeaderVisible(true);
        table.setLinesVisible(true);
        table.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

        viewer.setContentProvider(ArrayContentProvider.getInstance());

        return viewer;
    }

    private <T> TableViewerColumn addColumn(TableViewer viewer, String title, int width, Function<T, String> textProvider, EditingSupport editingSupport) {
        TableViewerColumn column = new TableViewerColumn(viewer, SWT.LEFT);
        column.getColumn().setText(title);
        column.getColumn().setWidth(width);
        column.getColumn().setResizable(true);
        column.getColumn().setMoveable(true);

        column.setLabelProvider(new ColumnLabelProvider() {
            @SuppressWarnings("unchecked")
            @Override
            public String getText(Object element) {
                String value = textProvider.apply((T) element);
                return value == null ? "" : value;
            }
        });

        column.setEditingSupport(editingSupport);

        return column;
    }

    private String[] getCodomainOptions() {
        DiagramModel signatureModel = getMainModel();
        List<String> options = new ArrayList<>();

        options.add("Boolean");
        options.add("Integer");
        options.add("Natural");
        options.add("Real");
        options.add("String");

        for (DomainSignature domain : signatureModel.getDomains()) {
            if (domain.getName() != null && !domain.getName().isBlank()) {
                options.add(domain.getName());
            }
        }

        return options.toArray(new String[0]);
    }

    private String nextDomainName() {
        DiagramModel signatureModel = getMainModel();
        return "Domain" + (signatureModel.getDomains().size() + 1);
    }

    private String nextFunctionName() {
        DiagramModel signatureModel = getMainModel();
        return "function" + (signatureModel.getFunctions().size() + 1);
    }

    private static class TextEditingSupport<T> extends EditingSupport {

        private final TableViewer viewer;
        private final Function<T, String> getter;
        private final BiConsumer<T, String> setter;

        public TextEditingSupport(TableViewer viewer, Function<T, String> getter, BiConsumer<T, String> setter) {
            super(viewer);
            this.viewer = viewer;
            this.getter = getter;
            this.setter = setter;
        }

        @Override
        protected CellEditor getCellEditor(Object element) {
            return new TextCellEditor(viewer.getTable());
        }

        @Override
        protected boolean canEdit(Object element) {
            return true;
        }

        @SuppressWarnings("unchecked")
        @Override
        protected Object getValue(Object element) {
            String value = getter.apply((T) element);
            return value == null ? "" : value;
        }

        @SuppressWarnings("unchecked")
        @Override
        protected void setValue(Object element, Object value) {
            setter.accept((T) element, String.valueOf(value));
            viewer.update(element, null);
        }
    }


    private static class MultilineTextEditingSupport<T> extends EditingSupport {

        private final TableViewer viewer;
        private final Function<T, String> getter;
        private final BiConsumer<T, String> setter;
        private final String title;

        public MultilineTextEditingSupport( TableViewer viewer, Function<T, String> getter, BiConsumer<T, String> setter, String title) {
            super(viewer);
            this.viewer = viewer;
            this.getter = getter;
            this.setter = setter;
            this.title = title;
        }

        @Override
        protected CellEditor getCellEditor(Object element) {
            String currentValue = getSafeValue(element);

            return new DialogCellEditor(viewer.getTable()) {
                @Override
                protected Object openDialogBox(Control cellEditorWindow) {
                    return openMultilineEditor(cellEditorWindow.getShell(), currentValue);
                }
            };
        }

        @Override
        protected boolean canEdit(Object element) {
            return true;
        }

        @Override
        protected Object getValue(Object element) {
            return getSafeValue(element);
        }

        @SuppressWarnings("unchecked")
        @Override
        protected void setValue(Object element, Object value) {
            setter.accept((T) element, String.valueOf(value));
            viewer.update(element, null);
        }

        @SuppressWarnings("unchecked")
        private String getSafeValue(Object element) {
            String value = getter.apply((T) element);
            return value == null ? "" : value;
        }

        private String openMultilineEditor(Shell parentShell, String currentValue) {
            Shell dialog = new Shell(parentShell, SWT.APPLICATION_MODAL | SWT.DIALOG_TRIM | SWT.RESIZE);
            dialog.setText(title);
            dialog.setLayout(new GridLayout(1, false));

            Label label = new Label(dialog, SWT.NONE);
            label.setText("Edit value / definition / initialization:");
            label.setLayoutData(new GridData(SWT.FILL, SWT.CENTER, true, false));

            StyledText text = new StyledText(dialog, SWT.BORDER | SWT.MULTI | SWT.WRAP | SWT.V_SCROLL);
            text.setText(currentValue);
            text.setLayoutData(new GridData(SWT.FILL, SWT.FILL, true, true));

            Composite buttons = new Composite(dialog, SWT.NONE);
            buttons.setLayoutData(new GridData(SWT.RIGHT, SWT.CENTER, true, false));
            buttons.setLayout(new GridLayout(2, false));

            final String[] editedValue = new String[] { currentValue };

            Button okButton = new Button(buttons, SWT.PUSH);
            okButton.setText("OK");
            okButton.addSelectionListener(new SelectionAdapter() {
                @Override
                public void widgetSelected(SelectionEvent event) {
                    editedValue[0] = text.getText();
                    dialog.close();
                }
            });

            Button cancelButton = new Button(buttons, SWT.PUSH);
            cancelButton.setText("Cancel");
            cancelButton.addSelectionListener(new SelectionAdapter() {
                @Override
                public void widgetSelected(SelectionEvent event) {
                    dialog.close();
                }
            });

            dialog.setDefaultButton(okButton);
            dialog.setSize(760, 420);
            dialog.open();

            while (!dialog.isDisposed()) {
                if (!parentShell.getDisplay().readAndDispatch()) {
                    parentShell.getDisplay().sleep();
                }
            }

            return editedValue[0];
        }
    }

    private static class ComboEditingSupport<T> extends EditingSupport {

        private final TableViewer viewer;
        private final Function<T, String> getter;
        private final BiConsumer<T, String> setter;
        private final Supplier<String[]> valuesSupplier;

        public ComboEditingSupport(TableViewer viewer, Function<T, String> getter, BiConsumer<T, String> setter, Supplier<String[]> valuesSupplier) {
            super(viewer);
            this.viewer = viewer;
            this.getter = getter;
            this.setter = setter;
            this.valuesSupplier = valuesSupplier;
        }

        @Override
        protected CellEditor getCellEditor(Object element) {
            return new ComboBoxCellEditor(viewer.getTable(), valuesSupplier.get(), SWT.READ_ONLY);
        }

        @Override
        protected boolean canEdit(Object element) {
            return true;
        }

        @SuppressWarnings("unchecked")
        @Override
        protected Object getValue(Object element) {
            String currentValue = getter.apply((T) element);
            String[] values = valuesSupplier.get();
            int selectedIndex = 0;

            for (int i = 0; i < values.length; i++) {
                if (values[i].equals(currentValue)) {
                    selectedIndex = i;
                }
            }

            return selectedIndex;
        }

        @SuppressWarnings("unchecked")
        @Override
        protected void setValue(Object element, Object value) {
            int index = (Integer) value;
            String[] values = valuesSupplier.get();

            if (index >= 0 && index < values.length) {
                setter.accept((T) element, values[index]);
                viewer.update(element, null);
            }
        }
    }
}