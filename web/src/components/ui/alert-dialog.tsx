import { type ButtonHTMLAttributes } from "react";
import { Button } from "./button";
import { Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle } from "./dialog";

export const AlertDialog = Dialog;
export const AlertDialogContent = DialogContent;
export const AlertDialogHeader = DialogHeader;
export const AlertDialogFooter = DialogFooter;
export const AlertDialogTitle = DialogTitle;
export const AlertDialogDescription = DialogDescription;
export const AlertDialogAction = (props: ButtonHTMLAttributes<HTMLButtonElement>) => <Button {...props} />;
export const AlertDialogCancel = (props: ButtonHTMLAttributes<HTMLButtonElement>) => <Button variant="secondary" {...props} />;
