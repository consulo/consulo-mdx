/*
 * Copyright 2013-2026 consulo.io
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.intellij.plugin.mdx;

import consulo.application.ReadAction;
import consulo.application.WriteAction;
import consulo.application.internal.TransferredWriteActionService;
import consulo.it.AllowLogError;
import consulo.it.CodeInsightTestFixture;
import consulo.it.HeadlessProjectExtension;
import consulo.language.codeStyle.CodeStyleManager;
import consulo.language.codeStyle.CodeStyleSettings;
import consulo.language.codeStyle.CodeStyleSettingsManager;
import consulo.language.codeStyle.internal.state.CodeStyleSchemeState;
import consulo.language.codeStyle.internal.state.CodeStyleXml;
import consulo.language.codeStyle.property.CodeStyleProperty;
import consulo.language.codeStyle.property.CodeStyleValues;
import consulo.language.codeStyle.property.StandardCodeStyle;
import consulo.language.psi.PsiDocumentManager;
import consulo.language.psi.PsiFile;
import consulo.project.Project;
import consulo.undoRedo.CommandProcessor;
import consulo.util.jdom.JDOMUtil;
import org.intellij.markdown.MarkdownLanguage;
import org.intellij.plugin.mdx.lang.MdxLanguage;
import org.intellij.plugins.markdown.lang.formatter.settings.MarkdownCodeStyle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.io.StringReader;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The code style of Markdown, which the formatter of MDX uses for the text.
 *
 * @author VISTALL
 * @since 2026-12-28
 */
@ExtendWith(HeadlessProjectExtension.class)
@AllowLogError({
    "consulo.language.impl.internal.psi.resolve.reference.ReferenceProvidersRegistryImpl",
    "consulo.xml.impl.internal.ExternalResource",
    "consulo.component.internal.NewExtensionPointImpl"
})
public class MdxCodeStyleTest {
    /**
     * As the versions before the properties have written it.
     */
    private static final String OLD_XML = """
        <value version="173">
          <Markdown>
            <option name="FORMAT_TABLES" value="false" />
            <option name="WRAP_TEXT_IF_LONG" value="false" />
          </Markdown>
        </value>
        """;

    private int myFileCount;

    @Test
    public void oldSettingsAreRead() throws Exception {
        CodeStyleSettings settings = new CodeStyleSettings();
        settings.loadState(CodeStyleXml.readScheme(JDOMUtil.load(new StringReader(OLD_XML))));
        CodeStyleValues values = settings.getValues(MarkdownLanguage.INSTANCE);
        assertThat(values.get(MarkdownCodeStyle.WRAP_TEXT_IF_LONG)).isFalse();
        assertThat(values.get(MarkdownCodeStyle.FORCE_ONE_SPACE_BETWEEN_WORDS)).isTrue();
        assertThat(settings.getValues(MdxLanguage.INSTANCE)).as("MDX is based on Markdown").isSameAs(values);

        CodeStyleSchemeState state = settings.getState();
        assertThat(state.getGroup("Markdown")).as("an option nothing reads is kept").containsEntry("FORMAT_TABLES", "false");
        CodeStyleSettings again = new CodeStyleSettings();
        again.loadState(state);
        assertThat(again.getValues(MarkdownLanguage.INSTANCE).isSame(settings.getValues(MarkdownLanguage.INSTANCE))).isTrue();
    }

    @Test
    public void nothingIsWrittenForDefaults() {
        CodeStyleSchemeState state = new CodeStyleSettings().getState();
        assertThat(state.getGroup("Markdown")).isNull();
        assertThat(state.getLanguage("Markdown")).isNull();
    }

    @Test
    public void spacesBetweenWords(CodeInsightTestFixture fixture) throws Exception {
        CodeStyleSettings settings = new CodeStyleSettings();
        assertThat(format(fixture, "The spice   must flow\n", settings)).isEqualTo("The spice must flow\n");

        turnOff(settings, MarkdownCodeStyle.FORCE_ONE_SPACE_BETWEEN_WORDS);
        assertThat(format(fixture, "The spice   must flow\n", settings)).isEqualTo("The spice   must flow\n");
    }

    @Test
    public void longText(CodeInsightTestFixture fixture) throws Exception {
        CodeStyleSettings settings = new CodeStyleSettings();
        settings.getValues(MarkdownLanguage.INSTANCE).set(StandardCodeStyle.RIGHT_MARGIN, 10);
        assertThat(format(fixture, "The spice must flow\n", settings)).isEqualTo("The spice\nmust flow\n");

        turnOff(settings, MarkdownCodeStyle.WRAP_TEXT_IF_LONG);
        assertThat(format(fixture, "The spice must flow\n", settings)).isEqualTo("The spice must flow\n");
    }

    private static void turnOff(CodeStyleSettings settings, CodeStyleProperty<Boolean> property) {
        settings.getValues(MarkdownLanguage.INSTANCE).set(property, false);
    }

    private String format(CodeInsightTestFixture fixture, String text, CodeStyleSettings settings) throws Exception {
        Project project = fixture.getProject();
        PsiFile file = fixture.addFileToProject("src/f" + myFileCount++ + "/dune.mdx", text);
        CodeStyleSettingsManager manager = CodeStyleSettingsManager.getInstance(project);
        manager.setTemporarySettings(settings);
        try {
            WriteAction.run(() -> project.getApplication()
                .getInstance(TransferredWriteActionService.class)
                .runOnEdtWithTransferredWriteActionAndWait(() -> CommandProcessor.getInstance().newCommand().project(project)
                    .run(() -> CodeStyleManager.getInstance(project).reformatText(file, 0, file.getTextLength()))));
        }
        finally {
            manager.dropTemporarySettings();
        }
        return ReadAction.compute(() -> PsiDocumentManager.getInstance(project).getDocument(file).getText());
    }
}
