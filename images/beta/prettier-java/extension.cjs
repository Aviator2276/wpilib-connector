// Use the pinned renderer and parser even in Gradle projects without npm.
const prettier = require("prettier");
const java = require("prettier-plugin-java");

exports.format = (text, eol) => prettier.format(text, {
  parser: "java",
  plugins: [java],
  endOfLine: eol,
});

exports.activate = context => {
  const vscode = require("vscode");
  context.subscriptions.push(vscode.languages.registerDocumentFormattingEditProvider("java", {
    async provideDocumentFormattingEdits(document, options, token) {
      const version = document.version;
      const text = document.getText();
      const formatted = await exports.format(text, document.eol === vscode.EndOfLine.CRLF ? "crlf" : "lf");
      if (token.isCancellationRequested || version !== document.version || formatted === text) return [];
      const range = new vscode.Range(document.positionAt(0), document.positionAt(text.length));
      return [vscode.TextEdit.replace(range, formatted)];
    },
  }));
};
